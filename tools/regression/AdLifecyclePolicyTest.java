package com.sockc.unicomhook;
public final class AdLifecyclePolicyTest {
    private static int n;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    private static final class Equal {public boolean equals(Object o){return true;}public int hashCode(){return 1;}}
    public static void main(String[] args){
        WeakIdentityRegistry<Long> keys=new WeakIdentityRegistry<>(2);
        Object a=new Equal(),b=new Equal(),c=new Equal();
        check(keys.add(a,1L),"first key");
        check(keys.add(b,2L),"identity not equals");
        check(keys.get(a)==1L&&keys.get(b)==2L,"separate values");
        check(!keys.add(a,3L)&&keys.get(a)==1L,"no overwrite");
        check(!keys.add(c,3L)&&keys.size()==2,"capacity preserves live keys");
        check(keys.get(c)==null,"unregistered key");
        check(!keys.add(null,4L)&&!keys.add(c,null),"null fail closed");
        MaxRewardSession max=new MaxRewardSession();
        check(!max.reward(a,b,1),"no display");
        check(max.displayed(a,b,10),"real display");
        check(max.active(11),"active protection");
        check(!max.displayed(a,b,12),"duplicate display");
        check(!max.reward(c,b,13),"foreign ad");
        check(!max.reward(a,c,14),"foreign listener");
        check(max.reward(a,b,15),"reward exact identity");
        check(!max.reward(a,b,16),"duplicate reward");
        check(!max.hidden(c,b,17),"foreign dismissal");
        check(max.hidden(a,b,18)&&!max.active(18),"matching dismissal");
        check(!max.reward(a,b,19),"stale reward");
        check(max.displayed(a,b,20),"new session");
        check(!max.displayed(c,b,21),"overlap");
        check(!max.reward(a,b,22),"ambiguous old");
        check(!max.reward(c,b,23),"ambiguous new");
        check(!max.hidden(a,b,24)&&max.active(24),"ambiguous dismissal retains guard");
        check(!max.active(20+RewardedAdSession.MAX_MS+1),"expire ambiguity");
        check(max.displayed(c,b,1000000),"next session");
        check(!max.active(999999),"clock reversal fail closed");
        RewardedAdSession google=new RewardedAdSession();
        long token=google.start(a,b,100);
        check(google.reward(token,b,101)&&google.hasReward(token,101),"reward before window");
        check(!google.canClose(token,c,101),"no window no close");
        check(google.bindWindow(token,c,102)&&google.canClose(token,c,102),"late binding");
        check(!google.bindWindow(token,a,103),"window change denied");
        check(!google.hasReward(token,104)&&!google.canClose(token,c,104),"ambiguity prevents scheduling");
        google.end(token);
        check(!google.hasReward(token,105),"ended");
        System.out.println("PASS "+n+" ad lifecycle policy cases");
    }
}
