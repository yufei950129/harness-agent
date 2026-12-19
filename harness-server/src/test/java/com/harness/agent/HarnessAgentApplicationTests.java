package com.harness.agent;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import io.agentscope.core.model.transport.HttpTransport;
import io.agentscope.core.model.transport.JdkHttpTransport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class HarnessAgentApplicationTests {

	@Autowired
	private HttpTransport modelHttpTransport;

	@Test
	void contextLoads() {
	}

	@Test
	void modelTransportDoesNotUseSharedReactorNettyEventLoops() {
		assertInstanceOf(JdkHttpTransport.class, modelHttpTransport);
	}
}
