package com.sockc.unicomhook;
import java.net.URI;
import java.util.Locale;

/** Only automatic main-frame redirects in a verified ordinary ad window. */
final class AdNavigationPolicy {
    enum Kind { NONE, STORE, APK }
    static Kind classify(String raw,boolean main,boolean redirect,boolean gesture,String method,
                         boolean verified,boolean userInput,boolean rewarded,boolean accessibility){
        if(!verified||userInput||rewarded||accessibility||!main||!redirect||gesture||!"GET".equals(method)||raw==null||raw.length()>2048)return Kind.NONE;
        try{
            URI u=new URI(raw);
            if(u.isOpaque()||u.getHost()==null||u.getUserInfo()!=null||u.getRawFragment()!=null||u.getPort()!=-1)return Kind.NONE;
            String scheme=u.getScheme().toLowerCase(Locale.ROOT),host=u.getHost().toLowerCase(Locale.ROOT);
            String path=u.getRawPath(),query=u.getRawQuery();
            if(path==null||path.indexOf('%')>=0||path.contains("..")||path.contains("//"))return Kind.NONE;
            boolean store=("market".equals(scheme)&&"details".equals(host)&&(path.isEmpty()||"/".equals(path)))
                    ||("https".equals(scheme)&&"play.google.com".equals(host)&&"/store/apps/details".equals(path));
            if(store&&query!=null&&query.matches("id=[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+"))return Kind.STORE;
            if(!"https".equals(scheme)||query!=null||!host.contains(".")||!path.matches("/[A-Za-z0-9_./-]+[.]apk"))return Kind.NONE;
            String lower=path.toLowerCase(Locale.ROOT);
            for(String word:new String[]{"login","auth","payment","pay","order","account","update","upgrade","reward","redeem","verify","token","backup","restore"})if(lower.contains(word)||host.contains(word))return Kind.NONE;
            return Kind.APK;
        }catch(Exception e){return Kind.NONE;}
    }
    static boolean sdkClient(String name){return name!=null&&(name.startsWith("com.google.android.gms.ads.")||name.startsWith("com.google.android.gms.internal.ads."));}
}
