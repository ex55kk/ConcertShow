package cn.concertshow;

import java.util.*;
import static cn.concertshow.Show.*;

final class Args {
    // 只在参数开头识别双引号。引号内支持转义，保留普通反斜线。
    static List<String> parse(String raw,boolean tab) {
        var result=new ArrayList<String>();
        boolean quoted=false, started=false;
        var token=new StringBuilder();
        for(int i=0;i<raw.length();i++) {
            char c=raw.charAt(i);
            if(c=='\\' && i+1<raw.length() && (raw.charAt(i+1)=='"' || raw.charAt(i+1)=='\\')) {
                token.append(raw.charAt(++i)); started=true;
            } else if(c=='"' && (quoted || !started)) {
                quoted=!quoted; started=true;
            } else if(Character.isWhitespace(c) && !quoted) {
                if(started) result.add(token.toString());
                token.setLength(0); started=false;
            } else { token.append(c); started=true; }
        }
        check(tab || !quoted,"歌曲名或歌手列表缺少右双引号。");
        if(started || tab) result.add(token.toString());
        return result;
    }
    static String quote(String s) { return "\""+s.replace("\\","\\\\").replace("\"","\\\"")+"\""; }
    static UUID uuid(String s) {
        try { return UUID.fromString(s); }
        catch(IllegalArgumentException ex) { throw new Fault("场次或玩家的唯一标识无效。"); }
    }
    static void size(String[] args,int count,String usage) {
        check(args.length==count,"用法：/concert "+usage);
    }
    static String low(String value) { return value.toLowerCase(Locale.ROOT); }
}
