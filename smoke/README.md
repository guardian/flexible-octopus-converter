# Packaged converter smoke

Prerequisites: Bash, Docker with Compose v2, GNU `timeout` (`gtimeout` on
macOS), and sbt with a host JDK (CI uses Corretto 11). The runner accepts an
already-built ZIP and uses sbt to stage the project's Scala compiler. The
Corretto container supplies Java 21. Build a fresh release ZIP or pass a downloaded ZIP to replay:

```sh
./scripts/test-smoke.sh
./scripts/test-smoke.sh /path/to/octopus-converter.zip
```

The ZIP is mounted read-only. The runner extracts its `lib/` JARs to scratch
and compiles [`Smoke.scala`](Smoke.scala) against them in the container. The
Java 21 invocation classpath contains only the smoke classes and release JARs.
The harness wraps [`example.json`](../src/test/resources/example.json) in a
single `bundle` event record and calls `com.gu.octopusthrift.Lambda::handler`.
This covers the packaged handler and publishing path; Lambda bootstrap,
event-source delivery, and deployed ARM64 behavior remain outside the smoke.

Each run starts a fresh MiniStack on an internal Compose network with no
published ports. It uses dummy credentials, disables instance metadata, and
provisions a single-shard output stream. No input stream, dead-letter queue,
or CloudWatch resource is needed. The local SDK endpoint is configured with
`OCTOPUS_KINESIS_ENDPOINT`; deployed Kinesis keeps its default client when
the variable is unset.

A separate Kinesis client reads from `TRIM_HORIZON` and uses the downstream
compact Thrift model to check Composer ID `5ecd2cc68f087412dad10d1d` and bundle
ID `15271690`. It allows 15 seconds for readback. An empty stream fails the
smoke even if the handler returned normally.

The last `Smoke phase` line identifies archive extraction, harness compilation,
handler load, stream setup, invocation, or readback/decode. The readback
reports the last record count and lag, and the sequence number when it found a
record. On failure the wrapper also prints recent MiniStack logs if started.
The runner removes its scratch files and tears down its Compose project and
volumes on exit.

## Validate the release gate

CI builds the ZIP once on Corretto 11. Both the Java 21 smoke and the
Riff-Raff job download the same immutable build artifact ID. Only the
Riff-Raff job has publication permissions, and it requires a successful smoke.

For a hosted validation on a test branch, manually dispatch the workflow
with `publish` unchecked. The Riff-Raff job should download the artifact but
skip the publication step. Change `ExpectedComposerId` in `Smoke.scala` on
the validation branch and repeat: the smoke should report the expected and
actual values and the whole Riff-Raff job should be skipped. Rerun the failed
jobs and compare the artifact ID in the build upload and smoke download logs;
the rerun should select the original ZIP. Restore the expected ID before release.
