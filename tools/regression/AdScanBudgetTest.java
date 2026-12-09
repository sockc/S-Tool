package com.sockc.unicomhook;
public final class AdScanBudgetTest{
    private static int n;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    public static void main(String[] args){
        AdScanBudget budget=new AdScanBudget(100,10000,150,3);
        check(!budget.active(99),"before start");
        check(!budget.claim(99),"clock reversal");
        check(budget.claim(100),"first scan");
        check(!budget.claim(249),"throttle");
        check(budget.claim(250),"spacing");
        check(budget.scans()==2,"count");
        check(budget.claim(400),"third scan");
        check(!budget.active(401)&&!budget.claim(550),"budget exhausted");
        AdScanBudget window=new AdScanBudget(100,10000,150,40);
        check(window.active(10100),"window boundary");
        check(!window.active(10101),"expired");
        check(window.claim(200),"active window");
        window.cancel();check(!window.active(201)&&!window.claim(400),"cancel irreversible");
        check(AdScanBudget.validClick(true,true,true,true,true,true),"eligible");
        for(int i=0;i<6;i++){
            boolean[] a={true,true,true,true,true,true};a[i]=false;
            check(!AdScanBudget.validClick(a[0],a[1],a[2],a[3],a[4],a[5]),"reject missing condition "+i);
        }
        boolean rejected=false;try{new AdScanBudget(0,0,1,1);}catch(IllegalArgumentException e){rejected=true;}
        check(rejected,"invalid window");
        System.out.println("PASS "+n+" ad scan budget cases");
    }
}
