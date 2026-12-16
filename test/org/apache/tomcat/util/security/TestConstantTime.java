/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.apache.tomcat.util.security;

import java.nio.charset.StandardCharsets;

import org.junit.Assert;
import org.junit.Test;

import org.apache.tomcat.util.buf.ByteChunk;

public class TestConstantTime {

    private static ByteChunk chunk(String s) {
        byte[] b = s.getBytes(StandardCharsets.ISO_8859_1);
        ByteChunk bc = new ByteChunk();
        bc.setBytes(b, 0, b.length);
        return bc;
    }


    @Test
    public void testByteChunkEqual() {
        Assert.assertTrue(ConstantTime.equals(chunk("RIGHTSECRET"), "RIGHTSECRET"));
    }


    @Test
    public void testByteChunkDifferent() {
        Assert.assertFalse(ConstantTime.equals(chunk("RIGHTSECRET"), "WRONGSECRET"));
        Assert.assertFalse(ConstantTime.equals(chunk("RIGHTSECRET"), "RIGHTSECREX"));
    }


    @Test
    public void testByteChunkDifferentLength() {
        Assert.assertFalse(ConstantTime.equals(chunk("RIGHTSECRET"), "RIGHTSECRE"));
        Assert.assertFalse(ConstantTime.equals(chunk("RIGHTSECRE"), "RIGHTSECRET"));
        Assert.assertFalse(ConstantTime.equals(chunk(""), "RIGHTSECRET"));
        Assert.assertFalse(ConstantTime.equals(chunk("RIGHTSECRET"), ""));
        Assert.assertTrue(ConstantTime.equals(chunk(""), ""));
    }


    @Test
    public void testByteChunkNonZeroStart() {
        byte[] b = "xxxRIGHTSECRETyyy".getBytes(StandardCharsets.ISO_8859_1);
        ByteChunk bc = new ByteChunk();
        bc.setBytes(b, 3, 11);
        Assert.assertTrue(ConstantTime.equals(bc, "RIGHTSECRET"));
        Assert.assertFalse(ConstantTime.equals(bc, "xxxRIGHTSEC"));
        Assert.assertFalse(ConstantTime.equals(bc, "WRONGSECRET"));
    }


    @Test
    public void testByteChunkNull() {
        Assert.assertTrue(ConstantTime.equals((ByteChunk) null, null));
        Assert.assertFalse(ConstantTime.equals((ByteChunk) null, "RIGHTSECRET"));
        Assert.assertFalse(ConstantTime.equals(chunk("RIGHTSECRET"), null));
    }
}
