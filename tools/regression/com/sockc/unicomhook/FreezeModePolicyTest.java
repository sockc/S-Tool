package com.sockc.unicomhook;

public final class FreezeModePolicyTest {
    private static int n;
    private static void check(boolean b){if(!b)throw new AssertionError("freeze mode case "+(n+1));n++;}
    public static void main(String[] args){
        check(FreezeModePolicy.legacy(false)==3);
        check(FreezeModePolicy.legacy(true)==7);
        check(!FreezeModePolicy.valid(-1));check(!FreezeModePolicy.valid(8));
        check(!FreezeModePolicy.has(8,1));check(!FreezeModePolicy.has(7,3));
        for(int mask=0;mask<8;mask++){
            check(FreezeModePolicy.valid(mask));
            check(!FreezeModePolicy.label(mask).isEmpty());
            for(int bit:new int[]{1,2,4}){
                check(FreezeModePolicy.has(mask,bit)==((mask&bit)!=0));
                check(FreezeModePolicy.set(mask,bit,true)==(mask|bit));
                check(FreezeModePolicy.set(mask,bit,false)==(mask&~bit));
            }
            for(int conditions=0;conditions<8;conditions++){
                boolean lock=(conditions&1)!=0,exit=(conditions&2)!=0,usage=(conditions&4)!=0;
                boolean expected=(mask&1)!=0&&lock||(mask&2)!=0&&exit&&usage||(mask&4)!=0&&(lock||exit)&&usage;
                check(FreezeModePolicy.usable(mask,lock,exit,usage)==expected);
            }
        }
        check(!FreezeModePolicy.usable(0,true,true,true));
        check(FreezeModePolicy.usable(4,true,false,true));
        check(FreezeModePolicy.usable(4,false,true,true));
        check(!FreezeModePolicy.usable(4,true,true,false));
        try{FreezeModePolicy.set(7,3,true);throw new AssertionError("invalid trigger");}catch(IllegalArgumentException e){n++;}
        System.out.println("PASS "+n+" independent freeze trigger and compatibility cases");
    }
}
