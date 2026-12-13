package gale.easy;

import java.util.*;

/** Portable setting declarations shared by generated and hand-written Java scripts. */
public final class ScriptSetting {
    public final String name,type;
    public final Object value;
    public final double min,max,step;
    public final String[] options;
    private ScriptSetting(String name,String type,Object value,double min,double max,double step,String[] options){
        if(name==null||name.trim().isEmpty()||name.length()>64)throw new IllegalArgumentException("参数名称须为 1–64 字符");
        this.name=name;this.type=type;this.value=value;this.min=min;this.max=max;this.step=step;this.options=options.clone();
    }
    public static ScriptSetting toggle(String name,boolean value){return new ScriptSetting(name,"boolean",value,0,0,0,new String[0]);}
    public static ScriptSetting text(String name,String value){return new ScriptSetting(name,"text",value,0,0,0,new String[0]);}
    public static ScriptSetting color(String name,String value){GaleScript.colorValue(value);return new ScriptSetting(name,"color",value,0,0,0,new String[0]);}
    public static ScriptSetting number(String name,double value,double min,double max,double step){
        if(!Double.isFinite(value)||!Double.isFinite(min)||!Double.isFinite(max)||!Double.isFinite(step)||min>max||step<=0||value<min||value>max)throw new IllegalArgumentException("数字参数的默认值、范围或步长无效: "+name);
        return new ScriptSetting(name,"number",value,min,max,step,new String[0]);
    }
    public static ScriptSetting choice(String name,String value,String... options){
        if(options.length<1||options.length>64||!Arrays.asList(options).contains(value))throw new IllegalArgumentException("选项参数缺少有效选项: "+name);
        return new ScriptSetting(name,"choice",value,0,0,0,options);
    }
}
