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
package org.apache.catalina.core;

import java.io.File;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Assert;
import org.junit.Test;

import org.apache.catalina.Context;
import org.apache.catalina.Lifecycle;
import org.apache.catalina.LifecycleEvent;
import org.apache.catalina.LifecycleListener;
import org.apache.catalina.Server;
import org.apache.catalina.startup.Tomcat;
import org.apache.catalina.startup.TomcatBaseTest;

/**
 * A listener may ask for the services while the server starts, stops, adds or removes one. Containers run it in another
 * thread, so the server must not hold the lock on the services meanwhile.
 */
public class TestStandardServer extends TomcatBaseTest {

    private final AtomicInteger seen = new AtomicInteger(-1);

    @Test
    public void testFindServicesDuringStart() throws Exception {
        Tomcat tomcat = getTomcatInstance();
        listen(tomcat.addContext("", docBase()), tomcat.getServer(), Lifecycle.START_EVENT);
        tomcat.start();
        Assert.assertEquals(1, seen.get());
    }

    @Test
    public void testFindServicesDuringStop() throws Exception {
        Tomcat tomcat = getTomcatInstance();
        listen(tomcat.addContext("", docBase()), tomcat.getServer(), Lifecycle.STOP_EVENT);
        tomcat.start();
        tomcat.stop();
        Assert.assertEquals(1, seen.get());
    }

    @Test
    public void testFindServicesDuringAddService() throws Exception {
        Tomcat tomcat = getTomcatInstance();
        tomcat.start();
        StandardService added = service(tomcat.getServer(), Lifecycle.START_EVENT);
        tomcat.getServer().addService(added);
        Assert.assertEquals(2, seen.get());
        Assert.assertTrue(added.getState().isAvailable());
    }

    @Test
    public void testFindServicesDuringRemoveService() throws Exception {
        Tomcat tomcat = getTomcatInstance();
        tomcat.start();
        StandardService added = service(tomcat.getServer(), Lifecycle.STOP_EVENT);
        tomcat.getServer().addService(added);
        tomcat.getServer().removeService(added);
        Assert.assertEquals(1, seen.get());
        Assert.assertFalse(added.getState().isAvailable());
        Assert.assertEquals(1, tomcat.getServer().findServices().length);
    }

    private StandardService service(Server server, String event) {
        StandardService service = new StandardService();
        service.setName("added");
        StandardEngine engine = new StandardEngine();
        engine.setName("added");
        engine.setDefaultHost("localhost");
        service.setContainer(engine);
        StandardHost host = new StandardHost();
        host.setName("localhost");
        engine.addChild(host);
        StandardContext context = new StandardContext();
        context.setName("");
        context.setPath("");
        context.setDocBase(docBase());
        context.addLifecycleListener(new Tomcat.FixContextListener());
        listen(context, server, event);
        host.addChild(context);
        return service;
    }

    private void listen(Context context, final Server server, final String event) {
        context.addLifecycleListener(new LifecycleListener() {
            @Override
            public void lifecycleEvent(LifecycleEvent e) {
                if (event.equals(e.getType())) {
                    // Asked from a thread of its own, so a lock held by the server fails the test and does not block it
                    Thread ask = new Thread(new Runnable() {
                        @Override
                        public void run() {
                            seen.set(server.findServices().length);
                        }
                    });
                    ask.start();
                    try {
                        ask.join(5000);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
        });
    }

    private static String docBase() {
        return new File(System.getProperty("java.io.tmpdir")).getAbsolutePath();
    }
}
