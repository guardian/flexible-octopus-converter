package com.gu.octopusthrift.util

import com.twitter.scrooge.ThriftStruct
import org.apache.thrift.protocol.TCompactProtocol
import org.apache.thrift.transport.TMemoryBuffer

object ThriftSerializer {

  def serializeToBytes(struct: ThriftStruct): Array[Byte] = {
    val buffer = new TMemoryBuffer(16384)
    val protocol = new TCompactProtocol(buffer)
    struct.write(protocol)
    buffer.getArray
  }
}
