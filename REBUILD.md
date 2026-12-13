# 重新打包

## 依赖
- `aapt2`、`zipalign`、`apksigner`（Android SDK build-tools）
- JDK（`javac`、`keytool`）
- 一个可用的 `android.jar`（API 23 即可；部分发行版 platform-35 的 jar 是坏的）

## 生成签名
```bash
keytool -genkeypair -keystore ~/zy.keystore -alias zhiyu \
  -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass android -keypass android -dname "CN=Zhiyu Studio"
```

## 打包
```bash
export ANDROID_JAR=$HOME/android-sdk/platforms/android-23/android.jar
export KEYSTORE=$HOME/zy.keystore
bash build.sh
```

## 注意
- **必须以 aapt2 输出的 base.apk 为底再追加** classes.dex / assets，不能整包重压，
  否则 `resources.arsc` 被压缩，Android 11+ 会拒绝安装（提示「与当前系统有兼容性问题」）。
- 重签名后与原版签名不同，覆盖安装会失败；先导出卡片再卸载。
