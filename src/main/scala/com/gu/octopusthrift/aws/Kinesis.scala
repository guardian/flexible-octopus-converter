package com.gu.octopusthrift.aws

import java.nio.ByteBuffer
import java.util.UUID

import com.amazonaws.ClientConfiguration
import com.amazonaws.client.builder.AwsClientBuilder.EndpointConfiguration
import com.amazonaws.services.kinesis.model.PutRecordRequest
import com.amazonaws.services.kinesis.{ AmazonKinesis, AmazonKinesisClientBuilder }
import com.gu.octopusthrift.Config
import com.gu.octopusthrift.services.Logging

class Kinesis(config: Config) extends Logging {

  private val kinesisClient: AmazonKinesis = sys.env.get("OCTOPUS_KINESIS_ENDPOINT") match {
    case Some(endpoint) =>
      AmazonKinesisClientBuilder
        .standard()
        .withEndpointConfiguration(new EndpointConfiguration(endpoint, sys.env("AWS_REGION")))
        .withClientConfiguration(
          new ClientConfiguration().withClientExecutionTimeout(5000).withMaxErrorRetry(0))
        .build()
    case None => AmazonKinesisClientBuilder.defaultClient()
  }

  def publish(message: Array[Byte]): Unit = {
    val partitionKey = UUID.randomUUID().toString

    logger.info("Publishing message to kinesis")

    val data = ByteBuffer.wrap(message)

    val request = new PutRecordRequest()
      .withStreamName(config.thriftStreamName)
      .withPartitionKey(partitionKey)
      .withData(data)

    try {
      val result = kinesisClient.putRecord(request)
      logger.info(s"Published kinesis message: $result")
    } catch {
      case e: Exception =>
        logger.error(s"kinesis putRecord exception message: ${e.getMessage}")
    }
  }
}
