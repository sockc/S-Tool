package com.sockc.unicomhook;

import java.text.DateFormat;
import java.util.Date;

/** Last observed result, not a promise of permanent root authorization. */
final class FreezeRootStatus {
    private static final class Observation {
        final String status;final long at;
        Observation(String status,long at){this.status=status;this.at=at;}
    }
    private static volatile Observation last=new Observation("尚未核验",0);
    private FreezeRootStatus(){}
    static synchronized String run(String command,int seconds)throws Exception{
        long start=System.nanoTime();
        FreezeRuntimeStats.hit(FreezeRuntimeStats.Event.ROOT_ATTEMPT);
        try{
            String result=RootCommandRunner.run(command,seconds);
            last=new Observation("最近 Root 核验成功",System.currentTimeMillis());return result;
        }catch(RootCommandRunner.Failure e){
            FreezeRuntimeStats.hit(FreezeRuntimeStats.Event.ROOT_FAILURE);
            last=new Observation(message(e.reason),System.currentTimeMillis());throw e;
        }catch(Exception e){
            FreezeRuntimeStats.hit(FreezeRuntimeStats.Event.ROOT_FAILURE);
            last=new Observation("Root 执行异常，状态未知",System.currentTimeMillis());throw e;
        }finally{FreezeRuntimeStats.add(FreezeRuntimeStats.Event.ROOT_MS,java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-start));}
    }
    static String message(RootCommandRunner.Reason reason){
        switch(reason){
            case SU_NOT_FOUND:return "未找到 su";
            case ROOT_NOT_VERIFIED:return "未获授权或 Root 无法核验";
            case START_FAILED:return "Root 启动失败";
            case TIMEOUT:return "Root 命令超时，结果需复查";
            case OUTPUT_INCOMPLETE:return "Root 输出不完整，结果需复查";
            default:return "Root 命令执行失败";
        }
    }
    static String describe(){
        Observation observed=last;
        return observed.at<=0?observed.status:observed.status+" · "+DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(observed.at));
    }
}
