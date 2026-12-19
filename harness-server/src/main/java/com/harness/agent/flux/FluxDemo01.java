package com.harness.agent.flux;

import org.reactivestreams.Subscription;
import reactor.core.publisher.BaseSubscriber;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.publisher.SignalType;
import reactor.core.scheduler.Schedulers;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

/**
 * Reactor Flux 与 Mono 的基础示例。
 *
 * <p>覆盖了单元素流（Mono）、多元素流（Flux）、线程调度、自定义元素处理、
 * 编程式创建序列、缓冲以及 doOnXXX 生命周期回调等知识点。</p>
 */
public class FluxDemo01 {
	/** 程序入口：以 fluxDoOn4 示例为例运行。 */
    public static void main(String[] args) throws IOException {
        fluxDoOn4();

    }
	/**
	 * Mono：只包含 0 或 1 个元素的响应式流。
	 */
    public static void mono(){
      Mono<Integer>  just= Mono.just(1);
      just.subscribe(e-> System.out.println("e"+e));
      Mono.empty();

    }

    /**
     * 线程可调度：响应式虽然是全异步，但默认仍使用当前线程执行
     * 发布、中间操作与订阅，可通过调度器指定线程池。
     */
    public static   void thread07(){
        // 有边界的弹性线程池：为每个任务创建单独线程，但限制最大并发线程数，
        // 适用于可能包含阻塞操作（如 JDBC 访问）的任务，是 elastic() 的替代方案
        Schedulers.boundedElastic();

        Flux.range(1,10)
                .publishOn(Schedulers.immediate()) //指定线程池 指定发布者的线程池
                .map(e->{
                    System.out.println("e"+e);
                    return e;
                })
                .subscribeOn(Schedulers.immediate()) //指定订阅者的线程池
                .subscribe();
    }
    /**
     * 自定义元素处理：用 handle 在流中间按需发射新元素或终止流。
     */
    public static void handle06(){
     Flux.range(1,10)
             .handle((value,sink)->{
         String user="1"+value;
        sink.next(user);// 向下游发送数据的通道，元素类型可以不确定
     });
    }
    /**
     * 以编程方式创建序列。
     *
     * <p>sink 是接收器/水槽/通道，用于把数据推送到流中。</p>
     */
    public static void fluxCreate05(){
        // 同步环境使用 generate
       Flux<Object> flux=    Flux.generate(sink->{
               for (int i = 0; i < 10; i++){
                   sink.next("哈哈哈"+i); //传递数据
               }

           });
        flux.subscribe(e-> System.out.println("e1"+e));
          // 本质上等价于 for 循环 + 1
      Flux<Object> flux1=  Flux.generate(()->0,// 0是初始值
                (state, sink)->{
            if(state<=10){
             sink.next(state);//把元素发出去
            }else{
                sink.complete();//完成
            }
            return state+1; //返回新的迭代值
        });
      // 异步环境下使用 create
        Flux.create(fluxSink ->  {
            fluxSink.next("hello");
        });

    }
	/**
	 * 缓冲区与限流示例：buffer 批量收集元素，limitRate 控制请求速率。
	 */
    public static void fluxDoOn4(){
        // 链接流
      // Flux.concat(Flux.just(1,2,3),Flux.just(4,5,6)).subscribe(e-> System.out.println("e"+e));
       Flux<List<Integer>> buffer = Flux.range(1,10)
               .buffer(3);//缓冲区 缓冲区大小为3 消费一次最多可以拿到3个元素，凑满数批量发给消费者
        buffer.subscribe(e-> System.out.println("e"+e));
        Flux.range(1,10000)
                .limitRate(100);//第一次取100个元素，如果75%的元素被处理，继续取75%的元素
    }
    /**
     * 响应式编程核心：看懂文档的弹珠图。
     *
     * <p>信号分为正常/异常（取消），SignalType 表示信号类型；
     * doOnXXX 表示各回调 API 的触发时机：</p>
     * <ul>
     *   <li>doOnNext：流中每个数据到达时触发；</li>
     *   <li>doOnEach：流中每个数据或信号到达时触发。</li>
     * </ul>
     * @throws IOException
     */
    public static void fluxRangeDoOnXXX03() throws IOException {
        Flux<Integer> integerFlux= Flux.range(1,10)
                .delayElements(Duration.ofSeconds(1))
                //doOnNext 代表流中一个元素到达之后触发的一个回调
                .doOnNext(e-> System.out.println("发布者当流的下一个元素到达之后doOnNext "+e))
                .doOnEach(signal->
                        System.out.println("发布者当流的(数据和信号)到达之后doOnEach "+signal))
                .doOnComplete(()-> System.out.println("发布者 流完成"))
                .doOnCancel(()->System.out.println("发布者流被取消"))
                // doOnError 只监听发布者异常，如果出错不会触发 doOnComplete 事件
                .doOnError((e)->System.out.println("发布者 流出错了"+e))
                .onErrorComplete();//流异常时把异常吃掉，输出正常信号;


        integerFlux.subscribe(new BaseSubscriber<Integer>() {
            @Override
            protected void hookOnComplete() {
                super.hookOnComplete();
                System.out.println("订阅者流完成");
            }

            @Override
            protected void hookOnError(Throwable throwable) {
                System.out.println("订阅者流出做了hookOnError ");
            }

            @Override
            protected void hookOnCancel() {
               System.out.println("订阅者流被取消");
            }
            // 先走发布者的 doOnNext，再走订阅者的 hookOnNext
            protected void hookOnNext(Integer value) {
                System.out.println("订阅者hookOnNext 元素到"+value);
                if(value<5){
                    // 接着发送一个请求
                    request(1);
                    if(value==3){
                    //  int i= 10/0; //发布者只能感知到流被取消，不能感知到错误
                    }
                }else {
                    // 通知发布者流被取消
                    cancel();
                }

            }
            @Override
            protected void hookFinally(SignalType type) {
               System.out.println("订阅者流完成");
            }
             // 生命周期钩子：订阅关系绑定的时候触发
            @Override
            protected void hookOnSubscribe(Subscription subscription) {
                System.out.println("订阅者和发布者绑定好了"+subscription);
                // super.hookOnSubscribe(subscription);
                request(1);
            }
        });
        System.in.read() ;
    }
    /**
     * 读 API 时可对照弹珠图理解各操作符。
     */
    public static void fluxDoOnXXX02() throws IOException {
        // 链式 API：下面的操作符作用于当前流
        Flux<Integer> integerFlux= Flux.just(1,2,3,4,5,6)
                // 每一个元素延迟 1 秒发出
                .delayElements(Duration.ofSeconds(1))
                // 事件回调，即使是一个空流也会执行
                .doOnComplete(()-> System.out.println("流完成"))
                .doOnCancel(()->System.out.println("流被取消"))
                .doOnError((e)->System.out.println("流出错了"+e))
                .doOnNext(e-> System.out.println("发布者当流的下一个元素到达之后doOnNext "+e));

        integerFlux.subscribe(new BaseSubscriber<Integer>() {
            @Override
            protected void hookOnComplete() {
                super.hookOnComplete();
                System.out.println("订阅者流完成");
            }

            @Override
            protected void hookOnError(Throwable throwable) {
                super.hookOnError(throwable);
            }

            @Override
            protected void hookOnCancel() {
                super.hookOnCancel();
            }
            // 先走发布者的 doOnNext，再走订阅者的 hookOnNext
           protected void hookOnNext(Integer value) {
               System.out.println("订阅者hookOnNext 元素到"+value);
               // 接着发送一个请求
               request(1);
            }
            @Override
            protected void hookFinally(SignalType type) {
                super.hookFinally(type);
            }

            @Override
            protected void hookOnSubscribe(Subscription subscription) {
                System.out.println("订阅者和发布者绑定好了"+subscription);
               // super.hookOnSubscribe(subscription);
                request(1);
            }
        });
        System.in.read() ;
    }
	/**
	 * 多元素流基础：Flux 的创建、订阅、广播以及 doOnXXX 回调。
	 */
    public static void flux01() {
        // 多元素的流
        Flux<String> flux = Flux.just("A", "B", "C");
        String last = flux.blockLast(); // 阻塞，最终返回 "C"
        System.out.println(last);
         // 流不消费就没有意义，必须通过订阅来消费
        flux.subscribe(e-> System.out.println("e1"+e));
        // 一个流可以有多个消费者，对于每个消费者流都一样，属于广播模式
        flux.subscribe(e-> System.out.println("e2"+e));
        // 每秒产生一个数字
       Flux<Long> interval = Flux.interval(Duration.ofSeconds(1));
       interval.subscribe(e-> System.out.println("e3"+e));
       // 空流：只有一个代表流完成的信号
        // 事件感知 API：当流发生某事件时触发回调 doOnXXX（Hook 钩子函数），流不订阅不会触发
      Flux<Object> objectFlux= Flux.empty()
               // 事件回调，即使是一个空流也会执行
              .doOnComplete(()-> System.out.println("完成"));
      objectFlux.subscribe(e-> System.out.println("e4"+e));

       // doOnXXX 订阅时触发回调，系统会调用提前定义好的钩子函数（HOOK）
        Flux<Integer> integerFlux= Flux.just(1,2,3,4,5,6)
                // 事件回调，即使是一个空流也会执行
                .doOnComplete(()-> System.out.println("完成"));
        integerFlux.subscribe(e-> System.out.println("e5"+e));
    }
}
