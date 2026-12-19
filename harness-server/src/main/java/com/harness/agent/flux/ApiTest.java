package com.harness.agent.flux;

import reactor.core.publisher.Flux;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Reactor Flux 常用操作符的示例与练习。
 *
 * <p>这里集中演示了 zip、merge、transform、concatMap、flatMap、filter 等
 * 响应式流操作符的用法，便于理解各操作符的行为差异。</p>
 */
public class ApiTest {
	/** 程序入口：以 transform 示例为例运行。 */
    public static void main(String[] args) {
        transform();
    }

	/**
	 * 演示错误处理相关操作符的占位示例。
	 *
	 * <p>被注释掉的代码展示了 try/catch 的旧写法，以及 onErrorResume、onErrorMap
	 * 在异常处理上的区别。</p>
	 */
    public static void error() {
       /* try{
           int i= 1/0;
        }catch (Exception e){
            throw  new Exception("");
        }*/
        //吃异常，抛新异常，消费者有感知
        //.onErrorResume(err->Flux.error(throw  new Exception("")));
        //吃异常，抛新异常，消费者有感知 推荐使用这种方式
       // .onErrorMap(err->  new Exception(""));
    }

    /**
     * zip 最多支持 8 个流压缩。
     *
     * <p>zipWith 会把两个流中的元素按下标一一配对，
     * 每次输出一个组合元组。</p>
     */
    public static void zip(){
        // tuple 元祖：两个流的元素会成对组合
     // Flux<Integer,String>

        Flux.just(1,2,3)
                .zipWith(Flux.just("a","b","c"))
                .log().subscribe();
         //1 a
        //2 b
        //3 c
    }
    /**
     * merge 合并多个流，元素类型可以不同，按时间序列交错合并。
     *
     * <ul>
     *   <li>mergeWith：与另一个流合并；</li>
     *   <li>mergeSequential：先完整消费第一个流再消费下一个流。</li>
     * </ul>
     */
    public static void merge(){
       Flux.merge(Flux.just(1,2,3),
                       Flux.just("hahha","aaa","bbb"))
               .log()
               .subscribe();
    }
    /**
     * 把流进行变形转换。
     *
     * <ul>
     *   <li>transform：无状态转换，不共享外部变量；</li>
     *   <li>transformDeferred：有状态转换，每次订阅时重新执行，可共享外部变量。</li>
     * </ul>
     */
    public static void transform(){
        AtomicInteger atomicr=new AtomicInteger(0);
    Flux<String> flux=    Flux.just("a","b","c").transformDeferred(values->{
         //++ atomicr
            if(atomicr.incrementAndGet()==1){
                return values.map(String::toUpperCase);
            }else{
                return values;
            }
        });
       // transform 无 defer 不会共享外部变量的值，属于无状态转换
        //订阅者1A
        //订阅者1B
       // 订阅者1C
      //  订阅者1A
       // 订阅者1B
        // 订阅者1C

        // transform 有 defer 会共享外部变量的值，属于有状态转换
       // 订阅者1A
         //  订阅者1B
      //  订阅者1C
        //  订阅者1a
      //  订阅者1b
          // 订阅者1c
        flux.subscribe(v-> System.out.println("订阅者1"+v));
        flux.subscribe(v-> System.out.println("订阅者1"+v));
    }
    /**
     * concatMap：一个元素可以展开成多个元素，对元素类型无限制。
     *
     * <ul>
     *   <li>concat：连接操作，把多个流按顺序连接；</li>
     *   <li>concatWith：连接操作，被连接的流与原流类型一致。</li>
     * </ul>
     */
    public static void concatMap(){
        Flux.just(1,2).concatMap(v->
             Flux.just(v+"->a")
        )
                .log()
                .subscribe();



    }
    /**
     * 扁平化：把一个元素展开成多个元素后继续向下游发送。
     */
    public static void flatMap() {
        Flux.just("张 三","李 四")
                .flatMap(v->{
                    String[] s=v.split(" ");
                    return Flux.fromArray(s);//把数据包装成多元素流
                })
                .log()
                .subscribe();//输出四个字

    }
	/**
	 * 过滤：只保留满足条件的元素继续向下游传递。
	 */
    public static void filter() {
        Flux.just(1,2,3,4,5,6)
                .filter(i -> i > 3)
                .log()
                .subscribe();
    }
}
