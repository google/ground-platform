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
package org.openforis.collectone.app.client.grpc.services

import org.openforis.collectone.app.client.grpc.GrpcWebTransport
import org.openforis.collectone.proto.feedback.FeedbackServiceServer
import org.openforis.collectone.proto.feedback.ListFeedbackRequest
import org.openforis.collectone.proto.feedback.ListFeedbackResponse
import org.openforis.collectone.proto.feedback.PrepareFeedbackMediaUploadRequest
import org.openforis.collectone.proto.feedback.PrepareFeedbackMediaUploadResponse
import org.openforis.collectone.proto.feedback.SubmitFeedbackRequest
import org.openforis.collectone.proto.feedback.SubmitFeedbackResponse
import org.openforis.collectone.proto.feedback.UpdateFeedbackReviewRequest
import org.openforis.collectone.proto.feedback.UpdateFeedbackReviewResponse

/**
 * [FeedbackServiceServer] that calls `openforis.collectone.v1.feedback.FeedbackService` over
 * [GrpcWebTransport].
 */
class RemoteFeedbackService(private val transport: GrpcWebTransport) : FeedbackServiceServer {
  override suspend fun SubmitFeedback(request: SubmitFeedbackRequest): SubmitFeedbackResponse =
    transport.unary(
      "/openforis.collectone.v1.feedback.FeedbackService/SubmitFeedback",
      request,
      SubmitFeedbackRequest.ADAPTER,
      SubmitFeedbackResponse.ADAPTER,
    )

  override suspend fun PrepareFeedbackMediaUpload(
    request: PrepareFeedbackMediaUploadRequest
  ): PrepareFeedbackMediaUploadResponse =
    transport.unary(
      "/openforis.collectone.v1.feedback.FeedbackService/PrepareFeedbackMediaUpload",
      request,
      PrepareFeedbackMediaUploadRequest.ADAPTER,
      PrepareFeedbackMediaUploadResponse.ADAPTER,
    )

  override suspend fun ListFeedback(request: ListFeedbackRequest): ListFeedbackResponse =
    transport.unary(
      "/openforis.collectone.v1.feedback.FeedbackService/ListFeedback",
      request,
      ListFeedbackRequest.ADAPTER,
      ListFeedbackResponse.ADAPTER,
    )

  override suspend fun UpdateFeedbackReview(
    request: UpdateFeedbackReviewRequest
  ): UpdateFeedbackReviewResponse =
    transport.unary(
      "/openforis.collectone.v1.feedback.FeedbackService/UpdateFeedbackReview",
      request,
      UpdateFeedbackReviewRequest.ADAPTER,
      UpdateFeedbackReviewResponse.ADAPTER,
    )
}
