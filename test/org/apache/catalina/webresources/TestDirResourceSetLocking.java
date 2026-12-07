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
package org.apache.catalina.webresources;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.Assert;
import org.junit.Test;

import org.apache.catalina.WebResource;
import org.apache.catalina.WebResourceSet;
import org.apache.catalina.startup.ExpandWar;

public class TestDirResourceSetLocking {

    private static final String PATH = "/locked.txt";
    private static final byte[] CONTENT = new byte[] { 'a', 'b', 'c' };

    @Test
    public void testReadWaitsForWriteOfSamePath() throws Exception {
        Path tempDir = Files.createTempDirectory("test", new FileAttribute[0]);
        File baseDir = tempDir.toFile();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        final CountDownLatch writeStarted = new CountDownLatch(1);
        final CountDownLatch releaseWrite = new CountDownLatch(1);
        try {
            TesterWebResourceRoot root = new TesterWebResourceRoot();
            final WebResourceSet resourceSet = new DirResourceSet(root, "/", baseDir.getAbsolutePath(), "/");
            resourceSet.setReadOnly(false);
            root.setMainResources(resourceSet);
            root.start();

            Future<Boolean> write = executor.submit(new Callable<Boolean>() {
                @Override
                public Boolean call() {
                    return Boolean.valueOf(
                            resourceSet.write(PATH, new BlockingInputStream(writeStarted, releaseWrite), true));
                }
            });
            Assert.assertTrue(writeStarted.await(10, TimeUnit.SECONDS));

            Future<WebResource> read = executor.submit(new Callable<WebResource>() {
                @Override
                public WebResource call() {
                    return resourceSet.getResource(PATH);
                }
            });

            try {
                read.get(2, TimeUnit.SECONDS);
                Assert.fail("Resource metadata was read while a write of the same path was in progress");
            } catch (TimeoutException expected) {
                // The read has to wait for the write
            }

            releaseWrite.countDown();
            Assert.assertTrue(write.get(10, TimeUnit.SECONDS).booleanValue());

            WebResource resource = read.get(10, TimeUnit.SECONDS);
            Assert.assertTrue(resource.isFile());
            Assert.assertEquals(CONTENT.length, resource.getContentLength());

            root.stop();
            root.destroy();
        } finally {
            releaseWrite.countDown();
            executor.shutdownNow();
            ExpandWar.delete(baseDir);
        }
    }


    private static class BlockingInputStream extends InputStream {

        private final CountDownLatch started;
        private final CountDownLatch release;
        private int position = 0;

        BlockingInputStream(CountDownLatch started, CountDownLatch release) {
            this.started = started;
            this.release = release;
        }

        @Override
        public int read() throws IOException {
            started.countDown();
            try {
                release.await();
            } catch (InterruptedException e) {
                throw new IOException(e);
            }
            return position < CONTENT.length ? CONTENT[position++] : -1;
        }
    }
}
