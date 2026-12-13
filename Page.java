package com.zhiyu.nativeapp;

import android.view.View;

/** 一个页面 = 一个独立单元：只负责产出自己的 View，不关心导航/路由。
 *  移植到其他平台时，只需替换各页面里用到的 Platform 能力（吐司、存储、网络、震动）。 */
public interface Page {
    String id();
    View build(MainActivity host);
}
