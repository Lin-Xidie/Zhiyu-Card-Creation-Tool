# 织语角色卡工坊 · 原生版（Native）

> 纯 Android 原生控件（Java + android.widget），只有「卡片预览」使用 WebView 渲染角色卡的 HTML/CSS。
> 版本 **1.65** · 作者 **白清越**

## 功能

- **卡面**：卡名、开场白、简介（纯文本 ≤500 字，渲染时转义，不执行任何 HTML）、模板四宫格、快捷入口
- **设定**：系统设定 / 用户设定
- **正则**：规则增删改、开关、正则 + 替换内容编辑
- **世界书**：多本世界书、条目编辑（关键词 / 常驻 / 启停）、世界书→开场白
- **参数**：temperature / max_tokens / dialog_count、**设备状态**（机型、系统、分辨率、CPU 核数、内存、存储、电量、电池温度、SoC 温度、GPU；显存 Android 不开放）、**画面无法显示时自动刷新**开关
- **插件**：规则包（玻璃卡面 / 行动按钮 / NPC 卡 / 引号高光 / 清理）、AI 写卡助手、源码 JSON
- **AI 写卡助手**：OpenAI 兼容接口，`/models` 拉取模型、流式思考与输出、停止生成、生成设定 / 开场白 / 世界书 / 整卡并写入
- **预览**：开场白 / 示例正文 / 简介三种场景，恢复模拟输入框；简介用模板渲染
- **源码**：One Dark 风格 JSON 高亮（原地打 span，不重设文本）、应用 / 格式化 / 复制
- **换玻璃**：底部导航抓取底图 → 模糊 → 回贴（真实背景磨砂）
- **手势**：底部导航长按 380ms 后拖到某个功能，松手切换（不改变排列）
- **高刷新率**：启动时请求设备支持的最高刷新率

## 结构

```
.
├── AndroidManifest.xml
├── src/com/zhiyu/nativeapp/
│   ├── MainActivity.java   # 全部界面与交互
│   ├── Card.java           # 卡片 JSON 存取
│   └── Ui.java             # 颜色 / 圆角 / 控件工具
├── res/                    # 图标、作者头像、字符串
├── assets/
│   ├── preview.html        # 预览壳（简介模板在这里）
│   └── engine.js           # 正则 → HTML 渲染引擎（WebView 预览用）
├── build.sh
└── docs/REBUILD.md
```

## 检查更新

应用内「关于 → 检查更新」按顺序读（**不需要任何 GitHub Token**）：

1. `releases/latest`
2. `/tags`（取最新 tag）
3. 仓库根目录 `version.json`

发版二选一：发一个 Release（tag 形如 `v1.65`），或把根目录 `version.json` 的 `version` 改成新版本号推上去。

## 打包

```bash
export ANDROID_JAR=/path/android.jar     # API 23+ 即可
export KEYSTORE=~/zy.keystore
bash build.sh
# 产物：build/Zhiyu-Native-v1.62.apk
```

> 本机没有 Gradle/AndroidX，全部用 `aapt2 + javac + d8` 直接出包，所以控件是纯 `android.widget`。

## 兼容

- 最低 **Android 7.0（API 24）**，targetSdk 34
- **无任何 .so**，32 / 64 位设备通用
- 已声明 INTERNET / VIBRATE，并允许 http 明文（自建接口）

## 1.63 新增

- 体检 Tab（本地 + 模型体检 + 一键修复）
- 提示音 / 过渡音效开关、本地背景音乐、连续 2 小时提醒
- 关于页版本连点 3 次 → 开发者选项（崩溃日志）

## 已知未做

- 卡片堆叠式浏览
- 识图审核（用视觉模型解释审核不通过原因）
- 模型余额 / 高峰时段 / 价格推荐（DeepSeek `/user/balance` 可接）
- 画图模型接入与生图
- 模板中心全量、布局画布、卡体检

## License

MIT © 2026 白清越
