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

import openforis.collectone.v1.feedback.FeedbackServiceServer
import openforis.collectone.v1.feedback.ListFeedbackRequest
import openforis.collectone.v1.feedback.ListFeedbackResponse
import openforis.collectone.v1.feedback.PrepareFeedbackMediaUploadRequest
import openforis.collectone.v1.feedback.PrepareFeedbackMediaUploadResponse
import openforis.collectone.v1.feedback.SubmitFeedbackRequest
import openforis.collectone.v1.feedback.SubmitFeedbackResponse
import openforis.collectone.v1.feedback.UpdateFeedbackReviewRequest
import openforis.collectone.v1.feedback.UpdateFeedbackReviewResponse
import org.openforis.collectone.app.client.grpc.GrpcWebTransport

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
