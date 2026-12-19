package com.harness.agent.flux;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;
import reactor.core.scheduler.Schedulers;
import reactor.util.context.Context;

import java.util.concurrent.LinkedBlockingDeque;

/**
 * Sinks 与 Context 的示例：展示响应式流中数据管道的类型以及上下文传播机制。
 */
public class SinksTest {
	/** 程序入口：演示 Context 在流中的向下游传播。 */
    public static void main(String[] args) {
      Flux.just(1,2,3)
              //.map(i->1+10)
              // 支持 context 的中间操作
              .transformDeferredContextual((flux,context)->{
                  return flux.map(i->i+"--->"+context.get("key"));
              })
              .contextWrite(Context.of("key","value"))
              // ThreadLocal 共享数据，上下游的所有人都能看到；context 则由下游传播到上游
              .subscribe();
      // 以前是命令式 controller -> service -> dao
        // 响应式：数据流期间共享数据使用 context API：context 可读写、contextView 只读，dao -> service -> controller
    }

    /**
     * ThreadLocal 在响应式编程中无法使用。
     *
     * <p>响应式数据流期间共享数据使用 context API：context 可读写、contextView 只读。</p>
     */
    public void contentApi() {

    }
	/**
	 * 批处理加并发：先缓冲再并行处理，最终排序收集结果。
	 */
    public void runOnce() {
        // 批处理加并发
        Flux.range(1,10).buffer(10)
                .parallel(0)
                .runOn(Schedulers.newParallel("yy"))
                .log()
                .flatMap(Flux::fromIterable)
                //.sorted((o1, o2) -> o2-o1)
                .collectSortedList(Integer::compareTo)
                .subscribe();
    }
	/**
	 * Sinks 常用工厂方法说明：unicast 单播、multicast 多播、replay 重放。
	 */
    public static void sinkTest() {
        // Sinks.many() 发送 Flux 数据
        // Sinks.one() 发送 Mono 数据
        // sinks：接收器、数据管道，所有数据都发送给一个订阅者
        // 单播：这个管道只能绑定单个订阅者（消费者）
        Sinks.many().unicast();
        // 多播：这个管道可以绑定多个订阅者（消费者）
        Sinks.many().multicast();
        // 重放：这个管道能重放元素，决定是否把之前的元素发送给后来的订阅者，底层使用队列缓存之前的数据
        Sinks.many().replay();

        Sinks.Many<Object> many= Sinks.many()
                .multicast()
                .onBackpressureBuffer();
    }
}
