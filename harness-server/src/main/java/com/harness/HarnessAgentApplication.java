package com.harness;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * HarnessAgent 应用的 Spring Boot 启动入口。
 *
 * <p>负责引导整个 Spring 容器，并通过 {@code scanBasePackages} 扫描
 * {@code com.harness} 包及其子包中的所有组件。</p>
 */
@SpringBootApplication(scanBasePackages = {"com.harness"})
public class HarnessAgentApplication {

	/**
	 * 应用主入口：启动 Spring Boot 应用。
	 *
	 * @param args 命令行参数
	 */
	public static void main(String[] args) {
		SpringApplication.run(HarnessAgentApplication.class, args);
	}

}
