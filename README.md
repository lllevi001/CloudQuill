# CloudQuill · 云笺

CloudQuill keeps an offline copy of an Obsidian vault on Android by downloading changes from iCloud Drive in mainland China.

云笺在 Android 手机上直接从国区 iCloud 云盘下载 Obsidian 笔记和附件，无需 Mac、Termux 或自建服务器。每次同步一个仓库。手机上的编辑不会上传到 iCloud。

**0.1.0 测试版**适用于 Android 8.0 及以上的 ARM64 设备，包名为 `cn.yunjian.notes`。真实国区账户登录和下载尚未验证。请先阅读[验证范围](#验证范围)和登录说明。仓库提供[源码构建步骤](#从源码构建)。

## 首次使用

1. 将 APK 传到手机并安装。若系统询问是否允许本次安装，核对来源后再继续。建议在非计费 Wi-Fi 网络下首次下载。
2. 先看云笺右上角的「使用说明」。本应用由第三方开发，未经 Apple 或 Obsidian 官方审核。登录使用 [rclone 的 iCloud 云盘连接模块](https://tip.rclone.org/iclouddrive/)，需要向本应用输入 Apple 账户、主密码和双重认证验证码。请仅在信任应用时使用。请勿向他人发送登录信息。
3. 登录后按提示输入验证码。可选择「改用短信验证」。云笺会列出国区 iCloud 云盘中 Obsidian 文件夹下的一级子目录。若列表为空，请核对网页版 iCloud 云盘中的目录结构。
4. 点选仓库。在系统文件选择器里进入内部存储的 Documents，建议新建并授权专用父目录，例如 Documents/云笺。应用会在其中建立以仓库名命名的子目录。已有同名文件夹时，名称可能带编号。以主页显示的「手机目录」为准。
5. 等待同步完成。在 Android 版 Obsidian 选择「使用现有仓库」→「此设备」，打开上一步的子目录，例如 `Documents/云笺/笔记`。英文界面对应 Use my existing vault → On this device。以后可直接在 Obsidian 打开这个仓库。

## 同步行为

- 首次选好目录会开启自动同步。默认每小时在非计费网络下检查，频率可选每 15 分钟、每小时、每 6 小时。由 Android 安排运行，省电模式和厂商后台限制可能推迟任务。需要马上更新时点「立即同步」。系统强行停止应用后，请重新打开云笺。
- 云端新增或更新的笔记和附件会下载到手机。隐藏项目（包括 .obsidian 配置目录）以及系统不支持的文件名会被略过。手机端编辑不会上传。云端删除或改名会留下旧副本。手机端删除的文件若仍在云端，下一次同步会重新下载。
- 下载时检查长度并校验写入结果。替换旧副本前比对上次记录的摘要，保护本机已改动的文件。若有冲突，先将手机上的修改另存到仓库外，在确认已有备份后移出冲突文件，再点「立即同步」获取云端内容。请勿用其他同步程序同时写入这个本地目录。
- 会话过期时需重新登录并选回仓库和原父目录。退出登录会关闭任务、清除本机会话和同步记录，已下载的笔记仍在手机上。后续首次登录可能会新建带编号的目录。
- 应用不把密码和验证码写入文件。登录会话使用 Android Keystore 管理的密钥进行 AES-GCM 加密，保存在本机应用私有目录。应用代码限制了同步方向，但登录会话仍可能拥有选中仓库之外的访问权限。下载的笔记保存在共享存储中，持有相应权限的其他应用可以读取它们。

## 验证范围

正式 APK 已在 Android 16 ARM64 模拟器安装、冷启动，并在模拟器断网时用虚构数据验证了登录失败提示。单独编译的 QA 版本使用离线样例，验证了验证码页面、仓库选择、系统文件夹授权、首次同步、手动触发系统后台任务后的增量更新、本地改动保护、退出登录及用 Obsidian 1.15.1 打开副本。主机端用本地 HTTPS 服务测试了目录解析、内容下载、文件截断和异常响应。

没有使用真实 Apple 账户。尚未验证国区真实登录、短信或受信设备验证码送达、真实云盘文件下载和手机长时间后台调度。非官方接口可能随服务端更新而失效。

## 从源码构建

本次使用 JDK 21、Android SDK Platform 36、Build Tools 36.0.0、NDK 28.2.13676358、Go 1.27.5、Python 3、Bash 和 zip。首次构建需要联网下载固定版本的 Go 模块。以下命令在 macOS 的 Bash 中从源码根目录执行，按本机情况设置 SDK 和 JDK 路径。请将 Go 放入 PATH。

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
export ANDROID_HOME="$HOME/Library/Android/sdk"
export PATH="$JAVA_HOME/bin:$PATH"
export CC="$ANDROID_HOME/ndk/28.2.13676358/toolchains/llvm/prebuilt/darwin-x86_64/bin/aarch64-linux-android26-clang"
export OUT="$(mktemp -d)"
export STORE="$OUT/yunjian.p12"
export PASSFILE="$OUT/keystore.pass"
umask 077
read -rsp "为新签名文件设置密码 " SIGN_SECRET
printf '\n'
printf '%s\n' "$SIGN_SECRET" > "$PASSFILE"
unset SIGN_SECRET
keytool -genkeypair -alias yunjian -storetype PKCS12 -keystore "$STORE" \
  -storepass:file "$PASSFILE" -keyalg RSA -keysize 3072 -validity 10000 \
  -dname "CN=Yunjian Local Android"
bash build.sh release
"$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --verbose "$OUT/release.apk"
echo "$OUT/release.apk"
```

以上示例为自建包创建独立签名，不能直接覆盖采用另一把密钥的安装包。需要长期维护自建包时，安全保存自己的签名文件和密码，下次构建直接配置 STORE 与 PASSFILE 使用原签名。切勿分发密钥或密码文件。

- `bash native/test.sh` 运行主机端测试，需要本机 clang。测试连接回环地址，使用临时测试证书和模拟数据。
- `bash build.sh qa` 产生仅供虚构数据测试的离线版本。请在干净的测试模拟器上运行。正式版只编译 release/Transport.java，测试数据不会进入正式 APK。
- native/build.sh 固定 rclone 模块版本并校验下载内容。native/prepare.py 在临时副本中调整国区登录地址、会话失效处理和异常下载响应。修改原生代码后先运行 `bash native/build.sh` 重新生成动态库，再打包。
- [licenses](licenses) 目录包含依赖许可，正式 APK 中也包含这些文件。仓库不含签名私钥、用户数据和预编译动态库。
