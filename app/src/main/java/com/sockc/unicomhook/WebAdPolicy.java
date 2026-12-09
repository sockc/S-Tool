package com.sockc.unicomhook;
import java.net.URI;
import java.util.Locale;

/** Narrow publisher-script rules, not a domain-wide DNS or socket firewall. */
final class WebAdPolicy {
    private static URI uri(String s){
        if(s==null||s.length()>4096)return null;
        try{
            URI u=new URI(s);
            if(!"https".equalsIgnoreCase(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null
                    ||(u.getPort()!=-1&&u.getPort()!=443)||u.getRawFragment()!=null)return null;
            return u;
        }catch(Exception e){return null;}
    }
    private static boolean sensitive(URI u){
        String s=(u.getHost()+"/"+u.getRawPath()+"?"+u.getRawQuery()).toLowerCase(Locale.ROOT);
        if(s.indexOf('%')>=0)return true;
        for(String k:new String[]{"login","signin","sign-in","auth","oauth","sso","pay","checkout","order","bank","wallet","account","captcha","verify","reward","rewarded","redeem","bonus","gift","token","download","install","passport","security","payment","purchase","transaction","consent","credential","激励","奖励","支付","登录"})if(s.contains(k))return true;
        return false;
    }
    static boolean safePage(String page){
        URI u=uri(page);
        return u!=null&&!sensitive(u)&&!adHost(u.getHost())&&u.getHost().contains(".");
    }
    private static boolean adHost(String h){
        h=h.toLowerCase(Locale.ROOT);
        return h.equals("pagead2.googlesyndication.com")||h.equals("securepubads.g.doubleclick.net")||h.equals("googletagservices.com");
    }
    static boolean eligible(String request,String method,boolean mainFrame,boolean redirect,boolean gesture,
                            String page,String referer,boolean sdkPresent,boolean protectedSession){
        if(sdkPresent||protectedSession||mainFrame||redirect||gesture||!"GET".equals(method)||!safePage(page))return false;
        URI r=uri(request),p=uri(page),ref=uri(referer);
        if(r==null||p==null||ref==null||sensitive(ref))return false;
        // Require the full observed page URL or browser's origin-only referrer.
        // No referrer, conflicting navigation, or unknown source means pass through.
        boolean exact=p.equals(ref);
        boolean origin=p.getHost().equalsIgnoreCase(ref.getHost())&&ref.getRawQuery()==null
                &&("/".equals(ref.getRawPath())||"".equals(ref.getRawPath()));
        if(!exact&&!origin)return false;
        String h=r.getHost().toLowerCase(Locale.ROOT),path=r.getRawPath();
        if(p.getHost().equalsIgnoreCase(h)||r.getRawQuery()!=null)return false;
        if(h.equals("pagead2.googlesyndication.com"))return "/pagead/js/adsbygoogle.js".equals(path)||"/pagead/show_ads.js".equals(path)||"/tag/js/gpt.js".equals(path);
        return (h.equals("securepubads.g.doubleclick.net")||h.equals("googletagservices.com"))&&"/tag/js/gpt.js".equals(path);
    }
}
