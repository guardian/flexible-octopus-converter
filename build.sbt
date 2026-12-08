name := "octopus-converter"

organization := "com.gu"

description := "AWS Lambda providing conversion between Octopus JSON and Thrift"

version := "1.0"

scalaVersion := "2.13.16"

scalacOptions ++= Seq(
  "-deprecation",
  "-encoding",
  "UTF-8",
  "-target:jvm-1.8",
  "-Ywarn-dead-code"
)
val awsSdkVersion = "1.12.791"
val jacksonVersion = "2.18.11"

libraryDependencies ++= Seq(
  "com.amazonaws" % "aws-lambda-java-core" % "1.2.3",
  "com.amazonaws" % "aws-lambda-java-log4j2" % "1.6.0",
  "com.amazonaws" % "aws-java-sdk-kinesis" % awsSdkVersion,
  "com.amazonaws" % "aws-java-sdk-sqs" % awsSdkVersion,
  "com.amazonaws" % "aws-java-sdk-cloudwatch" % awsSdkVersion,
  "com.amazonaws" % "aws-lambda-java-events" % "3.14.0",
  "org.slf4j" % "slf4j-simple" % "2.0.16",
  "org.scalactic" %% "scalactic" % "3.2.19",
  "org.scalatest" %% "scalatest" % "3.2.19" % "test",
  "com.typesafe.play" %% "play-json" % "2.10.7",
  "com.gu" %% "flexible-octopus-model" % "0.5.0",
  "org.apache.thrift" % "libthrift" % "0.24.0",
  "com.twitter" %% "scrooge-core" % "20.5.0"
)

dependencyOverrides ++= Seq(
  "org.apache.httpcomponents.client5" % "httpclient5" % "5.6.3",
  "org.apache.httpcomponents.core5" % "httpcore5" % "5.4.3",
  "org.apache.httpcomponents.core5" % "httpcore5-h2" % "5.4.3",
  "org.apache.logging.log4j" % "log4j-api" % "2.25.5",
  "org.apache.logging.log4j" % "log4j-core" % "2.25.5",
  "com.fasterxml.jackson.core" % "jackson-core" % jacksonVersion,
  "com.fasterxml.jackson.core" % "jackson-databind" % jacksonVersion,
  "com.fasterxml.jackson.core" % "jackson-annotations" % jacksonVersion,
  "com.fasterxml.jackson.datatype" % "jackson-datatype-jdk8" % jacksonVersion,
  "com.fasterxml.jackson.datatype" % "jackson-datatype-jsr310" % jacksonVersion,
  "com.fasterxml.jackson.dataformat" % "jackson-dataformat-cbor" % jacksonVersion,
  "org.apache.tomcat.embed" % "tomcat-embed-core" % "9.0.122"
)

enablePlugins(JavaAppPackaging)

Universal / topLevelDirectory := None
Universal / packageName := normalizedName.value

val stageSmokeCompiler = taskKey[Unit]("Stage the Scala compiler for the isolated packaged smoke")
stageSmokeCompiler := {
  val destination = file(sys.env("SMOKE_COMPILER_DIR"))
  IO.copy(scalaInstance.value.allJars.map(jar => jar -> (destination / jar.getName)))
}
