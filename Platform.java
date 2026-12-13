package com.zhiyu.nativeapp;

/** 平台能力边界：页面只通过这里调用系统能力，换平台时替换实现即可。 */
public interface Platform {
    void toast(String msg);
    void click();
    void ding(boolean ok);
    void vibrate(int ms);
    void openUrl(String url);
}
