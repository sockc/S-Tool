package com.sockc.unicomhook;

public final class FreezeRunPolicyTest {
    private static int n;
    private static void check(boolean b){if(!b)throw new AssertionError("freeze run case "+(n+1));n++;}
    public static void main(String[] args){
        for(int mask=0;mask<32;mask++){
            boolean opt=(mask&1)!=0,requested=(mask&2)!=0,unlocked=(mask&4)!=0,
                    notifications=(mask&8)!=0,rules=(mask&16)!=0;
            check(FreezeRunPolicy.restore(opt,requested,unlocked,notifications,rules)==(mask==31));
        }
        for(int mask=0;mask<8;mask++){
            boolean userStop=(mask&1)!=0,failure=(mask&2)!=0,requested=(mask&4)!=0;
            check(FreezeRunPolicy.requestedAfterStop(userStop,failure,requested)==(mask==4));
        }
        System.out.println("PASS "+n+" freeze boot restore and explicit stop cases");
    }
}
