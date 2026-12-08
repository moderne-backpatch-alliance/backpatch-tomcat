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
package org.apache.juli;

import java.util.logging.Formatter;
import java.util.logging.Level;
import java.util.logging.LogRecord;

import org.junit.Assert;
import org.junit.Test;

public class TestFormatterEscaping {

    private static final String RAW = "Text\u001bText\u0007\tTab";
    private static final String ESCAPED = "Text\\u001bText\\u0007\tTab";


    @Test
    public void testOneLineFormatterEscapesMessage() {
        doTestEscaped(new OneLineFormatter(), null);
    }


    @Test
    public void testOneLineFormatterEscapesStackTrace() {
        doTestEscaped(new OneLineFormatter(), new Exception(RAW));
    }


    @Test
    public void testJdkLoggerFormatterEscapesMessage() {
        doTestEscaped(new JdkLoggerFormatter(), null);
    }


    @Test
    public void testJdkLoggerFormatterEscapesStackTrace() {
        doTestEscaped(new JdkLoggerFormatter(), new Exception(RAW));
    }


    @Test
    public void testVerbatimFormatterDoesNotEscape() {
        LogRecord record = new LogRecord(Level.INFO, RAW);
        Assert.assertTrue(new VerbatimFormatter().format(record).contains(RAW));
    }


    private void doTestEscaped(Formatter formatter, Throwable t) {
        LogRecord record = new LogRecord(Level.INFO, t == null ? RAW : "Message");
        record.setLoggerName("org.apache.juli.TestFormatterEscaping");
        record.setThrown(t);
        String result = formatter.format(record);
        Assert.assertTrue(result, result.contains(ESCAPED));
        Assert.assertEquals(-1, result.indexOf('\u001b'));
        Assert.assertEquals(-1, result.indexOf('\u0007'));
    }
}
