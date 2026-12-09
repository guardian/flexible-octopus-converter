package smoke

import com.amazonaws.ClientConfiguration
import com.amazonaws.auth.{ AWSStaticCredentialsProvider, BasicAWSCredentials }
import com.amazonaws.client.builder.AwsClientBuilder.EndpointConfiguration
import com.amazonaws.services.kinesis.{ AmazonKinesis, AmazonKinesisClientBuilder }
import com.amazonaws.services.kinesis.model.{ GetRecordsRequest, Record, ShardIteratorType }
import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.events.KinesisEvent
import com.gu.flexibleoctopus.model.thrift.StoryBundle
import org.apache.thrift.protocol.TCompactProtocol
import org.apache.thrift.transport.TIOStreamTransport

import java.io.{ ByteArrayInputStream, IOException }
import java.lang.reflect.Modifier
import java.net.URI
import java.net.http.{ HttpClient, HttpRequest, HttpResponse }
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets.UTF_8
import java.nio.file.{ Files, Path }
import java.time.Duration
import scala.annotation.tailrec
import scala.concurrent.duration._
import scala.util.Using
import scala.util.control.NonFatal

object Smoke {
  private val Stream = sys.env("thriftStream")
  private val Endpoint = sys.env("OCTOPUS_KINESIS_ENDPOINT")
  private val ExpectedComposerId = "5ecd2cc68f087412dad10d1d"
  private val ExpectedBundleId = 15271690L
  private val ReadbackTimeout = 15.seconds

  def main(args: Array[String]): Unit = {
    val handler = Class
      .forName("com.gu.octopusthrift.Lambda", false, getClass.getClassLoader)
      .getMethod("handler", classOf[KinesisEvent], classOf[Context])
    require(Modifier.isStatic(handler.getModifiers), "Expected static com.gu.octopusthrift.Lambda::handler")

    println("Smoke phase: local stream setup")
    awaitMiniStack()
    val kinesis = AmazonKinesisClientBuilder
      .standard()
      .withEndpointConfiguration(new EndpointConfiguration(Endpoint, sys.env("AWS_REGION")))
      .withCredentials(new AWSStaticCredentialsProvider(new BasicAWSCredentials("test", "test")))
      .withClientConfiguration(new ClientConfiguration().withClientExecutionTimeout(2500).withMaxErrorRetry(0))
      .build()
    try {
      val shard = createStream(kinesis)
      println("Smoke phase: invoke com.gu.octopusthrift.Lambda::handler")
      handler.invoke(null, event(Path.of(args(0))), null)
      println(s"Handler returned; reading Kinesis output from $Stream/$shard")
      println("Smoke phase: output readback and Thrift decode")
      checkBundle(readRecord(kinesis, shard))
    } finally kinesis.shutdown()
  }

  private def awaitMiniStack(): Unit = {
    val request = HttpRequest
      .newBuilder(URI.create(s"$Endpoint/_ministack/health"))
      .timeout(Duration.ofSeconds(2))
      .build()
    val deadline = 30.seconds.fromNow
    Using.resource(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build()) { http =>
      @tailrec
      def await(): Unit = {
        val observation =
          try {
            val status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode()
            Option.when(status != 200)(s"HTTP $status")
          } catch {
            case e: IOException => Some(e.toString)
          }
        observation match {
          case None => ()
          case Some(last) =>
            require(deadline.hasTimeLeft(), s"MiniStack did not become ready at $Endpoint: $last")
            Thread.sleep(250)
            await()
        }
      }
      await()
    }
  }

  private def createStream(kinesis: AmazonKinesis): String = {
    kinesis.createStream(Stream, 1)
    val deadline = 15.seconds.fromNow
    @tailrec
    def awaitShard(): String = {
      val stream = kinesis.describeStream(Stream).getStreamDescription
      val status = stream.getStreamStatus
      if (status == "ACTIVE") {
        val shards = stream.getShards
        require(shards.size() == 1, s"Expected one shard in $Stream, got ${shards.size()}")
        shards.get(0).getShardId
      } else {
        require(deadline.hasTimeLeft(), s"$Stream did not become ACTIVE; last status: $status")
        Thread.sleep(250)
        awaitShard()
      }
    }
    awaitShard()
  }

  private def event(fixture: Path): KinesisEvent = {
    val payload = s"""{"type":"bundle","data":${Files.readString(fixture)}}"""
    val data = new KinesisEvent.Record()
    data.setSequenceNumber("1")
    data.setPartitionKey("smoke-input")
    data.setData(ByteBuffer.wrap(payload.getBytes(UTF_8)))
    val record = new KinesisEvent.KinesisEventRecord()
    record.setKinesis(data)
    val event = new KinesisEvent()
    event.setRecords(java.util.Collections.singletonList(record))
    event
  }

  private def readRecord(kinesis: AmazonKinesis, shard: String): Record = {
    val start = kinesis.getShardIterator(Stream, shard, ShardIteratorType.TRIM_HORIZON.toString).getShardIterator
    val deadline = ReadbackTimeout.fromNow

    @tailrec
    def poll(iterator: String, last: String): Record = {
      require(iterator != null, s"No output before shard iterator ended; last stream observation: $last")
      require(deadline.hasTimeLeft(), s"No output after $ReadbackTimeout; last stream observation: $last")
      val result =
        try kinesis.getRecords(new GetRecordsRequest().withShardIterator(iterator))
        catch {
          case NonFatal(e) => throw new IllegalStateException(s"GetRecords failed; last stream observation: $last", e)
        }
      val records = result.getRecords
      val observation = s"${records.size()} record(s), ${result.getMillisBehindLatest} ms behind latest"
      require(records.size() <= 1, s"Expected one output; last stream observation: $observation")
      if (records.isEmpty) {
        Thread.sleep(250)
        poll(result.getNextShardIterator, observation)
      } else {
        val record = records.get(0)
        println(s"Last stream observation: $observation; sequence ${record.getSequenceNumber}")
        record
      }
    }
    poll(start, "no GetRecords response")
  }

  private def checkBundle(record: Record): Unit = {
    val buffer = record.getData.duplicate()
    val bytes = new Array[Byte](buffer.remaining())
    buffer.get(bytes)
    val bundle = Using.resource(new TIOStreamTransport(new ByteArrayInputStream(bytes))) { transport =>
      StoryBundle.decode(new TCompactProtocol(transport))
    }
    require(
      bundle.composerId == ExpectedComposerId && bundle.id == ExpectedBundleId,
      s"Expected StoryBundle with Composer ID $ExpectedComposerId and bundle ID $ExpectedBundleId; " +
        s"got ${bundle.composerId} and ${bundle.id}")
    println(s"Decoded StoryBundle: Composer ID ${bundle.composerId}, bundle ID ${bundle.id}")
  }
}
