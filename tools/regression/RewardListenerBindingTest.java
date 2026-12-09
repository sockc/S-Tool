package com.sockc.unicomhook;
public final class RewardListenerBindingTest{
    private static int n;
    private static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);n++;}
    public static void main(String[] args){
        Object a=new Object(),b=new Object(),c=new Object(),l1=new Object(),l2=new Object(),l3=new Object();
        RewardListenerBinding binding=new RewardListenerBinding(2);
        check(binding.owner(l1)==null,"unknown");
        check(!binding.bind(null,a),"null listener");
        check(!binding.bind(l1,null),"null ad");
        check(binding.bind(l1,a)&&binding.owner(l1)==a,"first binding");
        check(binding.bind(l1,a),"same pair idempotent");
        check(binding.bind(l2,b)&&binding.owner(l2)==b,"second binding");
        check(!binding.bind(l3,c),"bounded");
        check(binding.owner(l1)==a,"no live eviction");
        check(!binding.bind(l1,b)&&binding.owner(l1)==null,"listener reuse ambiguous");
        check(!binding.bind(l1,a)&&binding.owner(l1)==null,"no stale rebind");
        check(binding.owner(l2)==b,"other listener unaffected");
        MaxRewardSession gdt=new MaxRewardSession(),ks=new MaxRewardSession();
        check(gdt.displayed(a,l1,100),"gdt show");
        check(ks.displayed(b,l2,101),"ks show");
        check(!gdt.reward(b,l2,102),"cross adapter rejected");
        check(!ks.hidden(a,l1,103),"foreign dismiss");
        check(gdt.reward(a,l1,104),"reward gdt");
        check(!gdt.reward(a,l1,105),"duplicate gdt");
        check(gdt.hidden(a,l1,106),"dismiss gdt");
        check(ks.active(106),"ks independent");
        check(ks.reward(b,l2,107),"ks reward");
        check(ks.hidden(b,l2,108),"ks close");
        check(!ks.reward(b,l2,109),"late reward ignored");
        System.out.println("PASS "+n+" reward listener binding cases");
    }
}
