/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package org.openforis.collectone.server.app

import com.squareup.wire.ProtoAdapter
import com.squareup.wire.WireRpc
import io.grpc.MethodDescriptor
import io.grpc.ServerServiceDefinition
import io.grpc.StatusException
import io.grpc.stub.ServerCalls
import io.grpc.stub.StreamObserver
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.lang.reflect.Method
import kotlin.coroutines.cancellation.CancellationException
import kotlin.reflect.full.callSuspend
import kotlin.reflect.jvm.kotlinFunction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.openforis.collectone.server.auth.Authenticator
import org.openforis.collectone.server.auth.Caller
import org.openforis.collectone.server.auth.CallerElement
import org.openforis.collectone.server.auth.currentCaller
import org.openforis.collectone.server.web.FailedPreconditionException
import org.openforis.collectone.server.web.RefusedRequestLog
import org.openforis.collectone.server.web.StatusMapper

/**
 * Exposes a Wire-generated `*Server` interface (for example `SurveyServiceServer`) as a grpc-java
 * [ServerServiceDefinition].
 *
 * Each interface method carries a [WireRpc] annotation with its gRPC path and message adapters, so
 * the bindings are derived at startup instead of generated. Every RPC is unary: the sync engine
 * polls `List*` RPCs instead of holding server streams open (`docs/technical/sync-engine.md`).
 * Failures map to gRPC statuses with [StatusMapper]: a thrown [StatusException] is sent as is,
 * [IllegalArgumentException] becomes `INVALID_ARGUMENT`, [FailedPreconditionException] becomes
 * `FAILED_PRECONDITION`, and unexpected failures become `INTERNAL`. Each call the server refuses is
 * logged once ([RefusedRequestLog]); unexpected failures are logged by [StatusMapper].
 *
 * The caller authenticated by [Authenticator.interceptor] is available to the implementation
 * through [currentCaller], after [bind]'s `beforeCall` ran for it.
 */
object WireGrpcBindings {

  /**
   * Binds every [WireRpc] method of [serviceInterface] to [implementation]. [beforeCall] runs
   * before each RPC with its caller (for example to register the user). Refused calls are logged to
   * [refusedRequests].
   */
  fun <T : Any> bind(
    serviceInterface: Class<T>,
    implementation: T,
    scope: CoroutineScope,
    refusedRequests: RefusedRequestLog = RefusedRequestLog(),
    beforeCall: suspend (Caller?) -> Unit = {},
  ): ServerServiceDefinition {
    val rpcs =
      serviceInterface.methods
        .mapNotNull { method -> method.getAnnotation(WireRpc::class.java)?.let { method to it } }
        .sortedBy { (_, rpc) -> rpc.path }
    require(rpcs.isNotEmpty()) { "${serviceInterface.name} has no @WireRpc methods" }
    val serviceName = rpcs.first().second.path.removePrefix("/").substringBefore('/')
    val builder = ServerServiceDefinition.builder(serviceName)
    for ((method, rpc) in rpcs) {
      require(method.parameterTypes.size == 2) {
        "${method.name} isn't a unary RPC; only unary RPCs are supported"
      }
      val descriptor =
        MethodDescriptor.newBuilder<Any, Any>()
          .setType(MethodDescriptor.MethodType.UNARY)
          .setFullMethodName(rpc.path.removePrefix("/"))
          .setRequestMarshaller(WireMarshaller(adapter(rpc.requestAdapter)))
          .setResponseMarshaller(WireMarshaller(adapter(rpc.responseAdapter)))
          .build()
      val handler =
        ServerCalls.asyncUnaryCall<Any, Any> { request, responses ->
          val caller = Authenticator.CALLER.get()
          scope.launch(CallerElement(caller)) {
            val call = UnaryCall(descriptor.fullMethodName, method, request, caller)
            serveUnary(call, implementation, responses, refusedRequests) { beforeCall(caller) }
          }
        }
      builder.addMethod(descriptor, handler)
    }
    return builder.build()
  }

  /** One call of the RPC [fullMethodName], served by [method], with its [request] and [caller]. */
  private class UnaryCall(
    val fullMethodName: String,
    val method: Method,
    val request: Any,
    val caller: Caller?,
  )

  private suspend fun serveUnary(
    call: UnaryCall,
    implementation: Any,
    responses: StreamObserver<Any>,
    refusedRequests: RefusedRequestLog,
    beforeCall: suspend () -> Unit,
  ) {
    val method = call.method
    try {
      beforeCall()
      val response = checkNotNull(method.kotlinFunction).callSuspend(implementation, call.request)
      responses.onNext(checkNotNull(response) { "${method.name} returned null" })
      responses.onCompleted()
    } catch (e: CancellationException) {
      throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Throwable) {
      // Top-level gRPC unary boundary maps any uncaught failure to a gRPC status.
      val failure = StatusMapper.toStatusException(e)
      if (StatusMapper.isRefusal(e)) {
        refusedRequests.record(call.fullMethodName, failure, call.request, call.caller?.userId)
      }
      responses.onError(failure)
    }
  }

  @Suppress("UNCHECKED_CAST")
  private fun adapter(adapterString: String): ProtoAdapter<Any> =
    ProtoAdapter.get(adapterString) as ProtoAdapter<Any>

  /** Encodes and decodes messages with a Wire [ProtoAdapter]. */
  private class WireMarshaller(private val adapter: ProtoAdapter<Any>) :
    MethodDescriptor.Marshaller<Any> {
    override fun stream(value: Any): InputStream = ByteArrayInputStream(adapter.encode(value))

    override fun parse(stream: InputStream): Any = adapter.decode(stream)
  }
}
