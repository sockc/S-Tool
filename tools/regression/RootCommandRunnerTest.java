package com.sockc.unicomhook;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.TimeUnit;

public final class RootCommandRunnerTest {
    static int checks;
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);checks++;}
    static final class FakeProcess extends Process {
        final InputStream output;
        final int exit;
        final boolean timeout;
        boolean killed;
        FakeProcess(String output,int exit,boolean timeout){
            this.output=new ByteArrayInputStream(output.getBytes(StandardCharsets.UTF_8));this.exit=exit;this.timeout=timeout;
        }
        public OutputStream getOutputStream(){return new ByteArrayOutputStream();}
        public InputStream getInputStream(){return output;}
        public InputStream getErrorStream(){return new ByteArrayInputStream(new byte[0]);}
        public int waitFor(){return exit;}
        public boolean waitFor(long t,TimeUnit u){return !timeout;}
        public int exitValue(){return exit;}
        public boolean isAlive(){return timeout&&!killed;}
        public void destroy(){killed=true;}
        public Process destroyForcibly(){destroy();return this;}
    }
    interface Task{void run()throws Exception;}
    static void fails(RootCommandRunner.Reason reason,Task t)throws Exception{
        try{t.run();throw new AssertionError("expected "+reason);}
        catch(RootCommandRunner.Failure e){check(e.reason==reason,"expected "+reason+" got "+e.reason);}
    }
    public static void main(String[] args)throws Exception{
        List<String> attempts=new ArrayList<>();
        String output=RootCommandRunner.run("read-only",1,(path,script)->{
            attempts.add(path);
            check(script.contains("id -u")&&script.contains("read-only"),"root check before command");
            if(path.equals("su"))throw new IOException("error=2, No such file or directory");
            return new FakeProcess("S_TOOL_ROOT_OK_V1\n-P OUTPUT ACCEPT\n",0,false);
        });
        check(attempts.equals(Arrays.asList("su","/system/bin/su")),"launch-only fallback");
        check(output.equals("-P OUTPUT ACCEPT"),"clean firewall output");
        attempts.clear();
        fails(RootCommandRunner.Reason.SU_NOT_FOUND,()->RootCommandRunner.run("test",1,(path,script)->{
            attempts.add(path);throw new IOException("error=2, No such file or directory");
        }));
        check(attempts.size()==4,"bounded candidates");
        attempts.clear();
        fails(RootCommandRunner.Reason.START_FAILED,()->RootCommandRunner.run("test",1,(path,script)->{
            attempts.add(path);throw new IOException("error=13, Permission denied");
        }));
        check(attempts.size()==1,"no fallback on permission error");
        attempts.clear();
        fails(RootCommandRunner.Reason.ROOT_NOT_VERIFIED,()->RootCommandRunner.run("test",1,(path,script)->{
            attempts.add(path);return new FakeProcess("Permission denied\n",1,false);
        }));
        check(attempts.size()==1,"no fallback after root denial");
        attempts.clear();
        fails(RootCommandRunner.Reason.COMMAND_FAILED,()->RootCommandRunner.run("test",1,(path,script)->{
            attempts.add(path);return new FakeProcess("S_TOOL_ROOT_OK_V1\niptables error\n",4,false);
        }));
        check(attempts.size()==1,"no repeated mutation");
        FakeProcess hung=new FakeProcess("",0,true);
        fails(RootCommandRunner.Reason.TIMEOUT,()->RootCommandRunner.run("test",1,(path,script)->hung));
        check(hung.killed,"terminate timed out process");
        fails(RootCommandRunner.Reason.ROOT_NOT_VERIFIED,()->RootCommandRunner.decode(0,"unexpected output"));
        check(RootCommandRunner.decode(0,"S_TOOL_ROOT_OK_V1\r\n") .isEmpty(),"empty successful output");
        System.out.println("PASS RootCommandRunner "+checks+" checks");
    }
}
