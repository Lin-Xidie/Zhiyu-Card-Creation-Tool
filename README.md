织语角色卡工坊 · 原生版（Native）纯 Android 原生控件（Java + android.widget），只有「卡片预览」使用 WebView 渲染角色卡的 HTML/CSS。
版本 2.0 · 作者 白清越一句话介绍本地写卡、格式互通、AI 陪写的角色卡工作室——从卡面、设定、正则到世界书，一张卡从灵感到成品都能在手机上完成。简介织语角色卡工坊是一款面向角色卡创作者的本地工具。它不依赖 Gradle / AndroidX，用 aapt2 + javac + d8 直接出包，安装包小、启动快；角色卡、世界书、聊天记录与 API Key 默认只保存在本机。2.0 在“能写卡”之外，补齐了“能把卡带走”和“写得舒服”：支持织语、SillyTavern V1–V3 与 PNG 角色卡的互相转换；可以把 Markdown 知识库拆成世界书并直接整合进卡；也加入了流式输出、本地/云端 TTS、不思考模式、语法检测、启动动画、按压泛光与流体云背景。2.0 新能力流式输出：AI 聊天、AI 助手、AI 改简介都逐字上屏，可随时停止；设置里可关闭。语音朗读：本地系统 TTS（离线）与云端 TTS（OpenAI 兼容 /audio/speech）二选一，支持音色、语速、自动朗读。不思考：不传 reasoning_effort，要求模型直接作答，适合快问快答。语法检测：检查括号 / 引号配对、连续标点、中文里的半角标点、重复词、连续空行，一键修复常见排版问题。多格式角色卡：解析织语 zhiyu_agent_v1、SillyTavern V1/V2/V3（含 character_book）与 PNG 内嵌卡（chara / ccv3）。一键导出：织语 JSON、SillyTavern V2 JSON、角色卡 PNG、插件包。世界书升级：世界书总览一屏看全，点哪本编辑哪本；MD / TXT 按标题与关键词拆条目，可新建一本或合并进当前卡。界面重做：新应用图标、启动光晕动画、全局页面过渡、底部导航自动收起、流体云背景。按压反馈：按键泛光与缩放跟随按压力度，震动强度可调，也可单独关闭。角色卡插件 0.6.1：内置状态机卡模型（变量 HUD / 状态条 / 心声 / 选项 / 推进关键词）。修复：主题色切换不生效、本地检测没有反馈。完整功能卡面与预览卡名、开场白、简介（纯文本 ≤500 字，渲染时转义，不执行 HTML）、2×2 模板四宫格。预览三种场景：开场白 / 示例正文 / 简介；简介由模板渲染。快捷入口：导入角色卡、导出为、知识导入、世界书总览、语法检测、角色卡插件、AI 聊天、音乐、教程。角色卡格式导入：织语 JSON（扁平或 data 包裹）、SillyTavern V1 / V2 / V3、PNG 内嵌卡、Markdown / TXT 知识库。导出：织语 JSON、SillyTavern V2 JSON、角色卡 PNG（内嵌 V2 数据）、插件包 JSON。所有格式都落到同一套卡面 / 设定 / 正则 / 世界书 / 参数编辑页；导出时保留织语扩展字段（user_setting、正则、CSS、音乐）。世界书多本世界书、条目增删改、关键词 / 常驻 / 启停。世界书总览：书名、条目数、描述一屏可见，点击直接编辑。知识导入：MD / TXT 按 # 标题拆条目，关键词： 行与标题自动成为触发词；无标题文档按自然段切分。可新建一本或合并到当前书，也支持 SillyTavern 世界书 JSON。世界书 → 开场白：取条目快速拼一段开场。正则与插件规则增删改、开关、正则与替换内容编辑，实时预览渲染效果。规则包：液态玻璃卡面 / 玻璃行动按钮 / NPC 玻璃卡 / 中文引号高光 / 内嵌音乐卡 / 清理规则。角色卡插件 0.6.1：变量 HUD、状态条、心声、选项、推进关键词、场景标题；规则 + CSS 一次写入，可随卡导出。插件包导入 / 导出（JSON：rules + css），导入自动去重。AI 助手与聊天OpenAI 兼容接口：Base URL、API Key、模型 ID、/models 拉取、接口检测、API 余额查询。AI 助手：聊天式写设定 / 开场白 / 世界书 / 整卡，流式思考与输出，可停止并写回。AI 聊天：按角色卡私聊，流式对话，支持剧情回顾、思考深度 / token、篇幅与余额。思考模式：不思考 / 自动 / 低 / 中 / 高。封禁检测：本地规则估算 + 视觉模型图文报告（只在你主动点“AI 图文报告”时上传图片）。语音朗读本地 TTS：系统语音包，离线可用；没有中文语音包会明确提示。云端 TTS：复用 API 接口，走 /audio/speech，支持音色与语速。每条回复旁「🔊 朗读」，可自动朗读、随时停止。参数与设备temperature / max_tokens / dialog_count 随卡保存。设备状态：机型、系统、分辨率、CPU 核数、内存、存储、电量、电池温度、SoC 温度、GPU（显存 Android 不开放）。实时帧率、画面无法显示时自动刷新、连续写卡 2 小时提醒。界面与交互新图标（自适应图标 + 多密度 mipmap）。启动动画：暗场 + 漂浮光晕 + 徽标 + 字距标题 + 发光进度条，轻点可跳过。所有主要按键按压泛光 + 缩放，跟随按压力度；震动强度可调。页面淡入上浮过渡；底部导航在编辑 / 子页面自动收起，上下滚动也会收起。流体云背景：低透明度渐变缓慢漂移，可关闭。提示音 9 种音色、背景音乐直链 / 本地音频、音量与循环。源码与备份完整 JSON 编辑器：One Dark 风格高亮、格式化、应用、复制。保存 / 另存为 JSON；卡存在本机应用私有目录，卸载会清空，重要卡请导出备份。version.json + 应用内更新公告，不联网也能看这一版改了什么。结构text复制.
──安卓Manifest.xml 没有任何文件
├── build.sh
├── version.json
├--src/com/Zhiyu/NativeApp/
│   ├── MainActivity.java     # 主界面、路由、卡面 / 设置 / 世界书 / 体检 / AI
│   ├── Card.java             # 卡片 JSON 存取
│   ├── CardIO.java           # 多格式解析 / 导出 / PNG 内嵌 / MD 知识库
│   ├── ChatPanel.java        # AI 聊天
│   ├── SetupWizard.java      # 首次引导 / 教程
│   ├── TtsKit.java           # 本地 / 云端 TTS
│   ├── GrammarKit.java       # 语法检测与一键修复
│   ├── Plugin061.java        # 角色卡插件 0.6.1
│   ├── SoundKit.java         # 9 种提示音合成
│   ├── MusicBox.java         # 背景音乐
│   ├── SplashView.java       # 启动动画
│   ├── CloudBg.java          # 流体云背景
│   ├── PressFx.java          # 按压泛光 / 缩放
│   ├── Haptics.java          # 震动强度
│   ├── Ui.java               # 颜色 / 圆角 / 控件工具
│   ├── Legal.java            # 免责声明 / 隐私 / API 条款
│   └── Page.java / Platform.java
├── res/                      # 图标、头像、字符串、弹窗样式
──资产/
│   ├── preview.html          # 预览壳（简介模板）
│   ├── engine.js             # 正则 → HTML 渲染引擎
│   ├── intro/*.html          # 简介模板
│   └── update_notes.json     # 应用内更新公告
└── docs/LEGAL.md             # 条款全文检查更新应用内「关于 → 检查更新」按顺序读取（不需要 GitHub Token）：releases/latest/tags（取最新 tag）仓库根目录 version.json发版二选一：发一个 Release（tag 形如 v2.0），或把根目录 version.json 的 version 改成新版本号推上去。打包bash复制export ANDROID_JAR=/path/android.jar      # API 23+ 即可
导出 KEYSTORE=~/zy.keystore 在一个单元中,
bash build.sh
# 产物：build/Zhiyu-Native-v2.0.apk本机没有 Gradle / AndroidX，全部用 aapt2 + javac + d8 直接出包，所以控件是纯 android.widget。兼容最低 Android 7.0（API 24），targetSdk 34。无任何 .so，32 / 64 位设备通用。已声明 INTERNET / VIBRATE，允许 http 明文（自建接口）。签名与 1.68 一致，可直接覆盖安装。条款与制作信息使用前请阅读应用内《免责声明》《隐私服务条款》《API 调用条款》（设置 → 帮助与关于，或 docs/LEGAL.md）。底层内核由：无聊大佬制作插件部分训练：金熙媛妈妈～所有维护与技术支持及完善由：白清越（3819545992）赞助与支持：13828916205赞赏完全自愿，不影响任何功能。LicenseMIT 
© 2026 白清越
