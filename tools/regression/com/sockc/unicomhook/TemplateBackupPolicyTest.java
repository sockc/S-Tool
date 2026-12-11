package com.sockc.unicomhook;

import java.nio.charset.StandardCharsets;
import java.util.*;

public final class TemplateBackupPolicyTest {
    private static int count;
    private static void check(boolean ok){if(!ok)throw new AssertionError("template backup case "+(count+1));count++;}
    private static void reject(Runnable action){try{action.run();throw new AssertionError("expected rejection");}catch(IllegalArgumentException e){count++;}}
    private static byte[] bytes(String value){return value.getBytes(StandardCharsets.UTF_8);}
    public static void main(String[] args){
        String cap=FeatureRegistry.UNIVERSAL_CLIPBOARD,other=FeatureRegistry.UNIVERSAL_LOCATION;
        Map<String,Set<String>> local=new LinkedHashMap<>();
        local.put("常用模板",new LinkedHashSet<>(Arrays.asList(cap,other)));
        local.put("Ads",Collections.singleton(cap));
        Map<String,Set<String>> incoming=new LinkedHashMap<>();
        incoming.put("常用模板",new LinkedHashSet<>(Arrays.asList(other,cap)));
        incoming.put("ads",Collections.singleton(other));
        incoming.put("新模板",Collections.singleton(other));
        byte[] encoded=TemplateBackupPolicy.encode(incoming);
        check(TemplateBackupPolicy.decode(encoded).equals(incoming));
        check(TemplateBackupPolicy.decode(bytes(new String(encoded,StandardCharsets.UTF_8).replace("\n","\r\n"))).equals(incoming));
        check(TemplateBackupPolicy.decode(TemplateBackupPolicy.encode(Collections.emptyMap())).isEmpty());
        check(new String(encoded,StandardCharsets.UTF_8).startsWith(TemplateBackupPolicy.HEADER+"\n"));
        TemplateBackupPolicy.Plan plan=TemplateBackupPolicy.merge(local,incoming);
        check(plan.additions.keySet().equals(Collections.singleton("新模板")));
        check(plan.identical.equals(Collections.singleton("常用模板")));
        check(plan.conflicts.equals(Collections.singleton("ads")));
        check(plan.sameAs(TemplateBackupPolicy.merge(local,incoming)));
        check(local.size()==2&&local.get("Ads").equals(Collections.singleton(cap)));
        local.putAll(plan.additions);
        check(TemplateBackupPolicy.merge(local,incoming).additions.isEmpty());
        check(!plan.sameAs(TemplateBackupPolicy.merge(local,incoming)));
        reject(()->TemplateBackupPolicy.decode(null));
        reject(()->TemplateBackupPolicy.decode(new byte[0]));
        reject(()->TemplateBackupPolicy.decode(new byte[TemplateBackupPolicy.MAX_BYTES+1]));
        reject(()->TemplateBackupPolicy.decode(new byte[]{(byte)0xc3,0x28}));
        reject(()->TemplateBackupPolicy.decode(bytes("S-Tool-Templates/2\n")));
        reject(()->TemplateBackupPolicy.decode(bytes("S-Tool-Config/1\n"+cap+"=1\n")));
        reject(()->TemplateBackupPolicy.decode(bytes(TemplateBackupPolicy.HEADER+"\nA\t"+cap+"\nA\t"+cap+"\n")));
        reject(()->TemplateBackupPolicy.decode(bytes(TemplateBackupPolicy.HEADER+"\nA\t"+cap+"\na\t"+cap+"\n")));
        reject(()->TemplateBackupPolicy.decode(bytes(TemplateBackupPolicy.HEADER+"\nA\t"+cap+","+cap+"\n")));
        reject(()->TemplateBackupPolicy.decode(bytes(TemplateBackupPolicy.HEADER+"\nA\t"+cap+".app.com.example.target\n")));
        reject(()->TemplateBackupPolicy.decode(bytes(TemplateBackupPolicy.HEADER+"\nA\t"+FeatureRegistry.UNIVERSAL_TOOLS+"\n")));
        reject(()->TemplateBackupPolicy.decode(bytes(TemplateBackupPolicy.HEADER+"\nA\t"+FeatureRegistry.UNIVERSAL_REWARDED_CLOSE+"\n")));
        reject(()->TemplateBackupPolicy.decode(bytes(TemplateBackupPolicy.HEADER+"\nA\t\n")));
        reject(()->TemplateBackupPolicy.decode(bytes(TemplateBackupPolicy.HEADER+"\n A\t"+cap+"\n")));
        reject(()->TemplateBackupPolicy.decode(bytes(TemplateBackupPolicy.HEADER+"\nA\t"+cap+"\n\n")));
        Map<String,Set<String>> full=new LinkedHashMap<>();
        for(int i=0;i<40;i++)full.put("模板"+i,Collections.singleton(cap));
        check(TemplateBackupPolicy.decode(TemplateBackupPolicy.encode(full)).size()==40);
        reject(()->TemplateBackupPolicy.merge(full,incoming));
        full.put("额外模板",Collections.singleton(cap));
        reject(()->TemplateBackupPolicy.encode(full));
        reject(()->ConfigBackupPolicy.decode(encoded));
        System.out.println("PASS "+count+" template backup codec and merge cases");
    }
}
