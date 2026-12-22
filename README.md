# CloudQuill · 云笺

CloudQuill downloads files from iCloud Drive in mainland China to Android for offline use. Browse iCloud Drive and choose one folder at any depth to sync, including its subfolders.

云笺将国区 iCloud 云盘中的文件单向同步到 Android 手机。手机可以定时下载新增和更新的文件，断网后也能打开本地副本。同步无需 Mac、Termux 或自建服务器。

**0.1.1 测试版**适用于 Android 8.0 及以上的 ARM64 设备。真实国区账户登录和下载尚未验证，详见[验证范围](#验证范围)。

## 可以同步哪些文件

**从 iCloud 云盘逐层进入任意可见文件夹，点「同步此文件夹」即可选中它。** 每次同步一个文件夹，包含其子目录中的普通文件，保留原有目录结构。可下载的文件包括 Markdown、图片、PDF 和视频。手机上无需安装 Obsidian。

| 云端路径示例 | 选择和下载方式 |
| --- | --- |
| `工作/` | 进入「工作」后直接同步整个文件夹 |
| `工作/资料/手册.pdf` | 进入「工作 → 资料」再同步，只下载「资料」及其子目录中的文件 |
| `Obsidian/笔记/` | 进入「Obsidian → 笔记」后同步，已有绑定可以继续使用 |
| `Obsidian/笔记/.obsidian/` | 跳过以点开头的隐藏目录和文件 |

选择页只列出文件夹。如果提示「没有子文件夹」，当前目录仍可能包含可下载的文件。云盘根目录仅用于浏览。暂不支持同时同步多个目录或上传手机上的修改。

## 首次使用

1. 按[源码构建步骤](#从源码构建)生成 APK，安装到手机。首次下载建议使用非计费 Wi-Fi。
2. 打开云笺，阅读右上角的「使用说明」和下方的[账户与文件安全](#账户与文件安全)，确认信任应用后再登录。按提示输入双重认证验证码，也可以选择「改用短信验证」。
3. 在「选择同步文件夹」页面点开云端文件夹，可继续进入子目录或返回上一级。核对顶部路径后点「同步此文件夹」。
4. 在系统文件选择器中，进入手机内部存储，建议新建并授权专用父目录，例如 `Documents/云笺`。云笺会在其中创建与云端文件夹同名的子目录。已有同名目录时，新目录可能带编号。
5. 首次同步完成后，在主页核对「云端目录」和「手机目录」，用文件管理器或对应的应用打开本地副本。

要更换同步来源，点主页的「切换文件夹」。取消手机文件夹授权会保留原绑定。切换成功后，之前下载的文件仍留在手机上。

### 在 Obsidian 中打开笔记

假设选中的是 `Obsidian/笔记/`，授权的手机父目录是 `Documents/云笺`。在 Android 版 Obsidian 选择「使用现有仓库」→「此设备」，再选择 `Documents/云笺/笔记`。若实际目录名带编号，以云笺主页显示的路径为准。

## 同步与冲突处理

- **定时检查**默认每小时在非计费网络下执行，也可以改为每 15 分钟或每 6 小时。Android 的省电策略可能推迟任务。需要马上更新时点「立即同步」。强行停止应用后，重新打开云笺可恢复调度。
- **文件更新**会先检查下载长度和写入结果。替换旧副本前，云笺会比对上次下载的文件摘要。若发现手机上的文件已被修改，云笺会跳过该文件并记录冲突。系统不支持的文件名也会被略过。
- **处理冲突**时，先把手机上的修改另存到同步目录外。确认备份可用后，将冲突文件移出同步目录，再点「立即同步」下载云端版本。
- **在云端删除或重命名文件**后，手机上仍会保留旧副本。如果只删除手机上的副本，下次同步会从云端重新下载。

## 账户与文件安全

云笺是第三方应用，未经 Apple 或 Obsidian 官方审核。应用通过 [rclone 的 iCloud 云盘连接模块](https://tip.rclone.org/iclouddrive/) 登录，需要在手机上输入 Apple 账户、主密码和双重认证验证码。**单向下载由应用代码控制，登录会话可能拥有所选目录之外的访问权限。** 请勿向他人发送登录信息。

- 应用不把密码和验证码写入文件。登录会话使用 Android Keystore 管理的密钥进行 AES-GCM 加密，保存在应用私有目录。
- 会话过期时需要重新登录并选回原目录。退出登录会关闭定时任务、清除本机会话和同步记录，已下载的文件会保留。
- 本地副本位于手机共享存储，持有相应权限的其他应用可以读取。请避免用多个同步程序同时写入该目录。

## 验证范围

- 在 Android 16 ARM64 模拟器上安装并冷启动了 release 包。QA 包使用离线样例，验证了逐层浏览、返回上级、选择顶层或嵌套文件夹、取消授权、切换同名文件夹，以及从旧版 Obsidian 绑定覆盖升级。手动触发系统后台任务后，新增的云端版本能下载到子目录，手机上编辑过的文件保留并标记为冲突。
- 主机端测试通过本地 HTTPS 服务模拟普通云盘目录和应用目录，覆盖隐藏项过滤、空目录、内容下载、文件截断和异常响应。
- 旧版还验证过断网登录失败提示、退出登录和用 Obsidian 1.15.1 打开本地副本。

没有使用真实 Apple 账户。尚未验证国区真实登录、短信或受信设备验证码送达、真实云盘文件下载和手机长时间后台调度。非官方接口可能随服务端更新而失效。

## 从源码构建

Android 包名为 `cn.yunjian.notes`。本次使用 JDK 21、Android SDK Platform 36、Build Tools 36.0.0、NDK 28.2.13676358、Go 1.27.5、Python 3、Bash 和 zip。首次构建需要联网下载固定版本的 Go 模块。以下命令在 macOS 的 Bash 中从源码根目录执行，按本机情况设置 SDK 和 JDK 路径。请将 Go 放入 PATH。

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
