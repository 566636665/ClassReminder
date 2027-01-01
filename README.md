# ClassReminder · 课程表



一个用纯 Java 手写的 Android 课程表 App（无 Gradle 构建，APK 约 100 KB）。



## ✨ 功能



- **课表同步**：从学校教务系统（强智科技）拉取课表；支持「全部周」+ 逐周同步，自动合并学校的临时调课

- **周次切换**：按周查看 / 全部周；周末可自动切换到下一周；表头显示每天日期（点击表头查看本周全部日期）

- **上课提醒**：提前 N 分钟通知（默认 20 分钟，可自定义），开机自动恢复提醒

- **成绩查询**：一键查询、成绩颜色分级、加权平均分 / 平均绩点 / 不及格门数汇总，支持导出 CSV

- **学习通作业**：原生列表，按 已完成 / 未完成 / 已打回 分类，显示分数与打回理由（已完成优先判定；打回后重新提交的作业算已完成）

- **下雨预警**：上课时段可能下雨时首页置顶黄色提示，可按小时精确判断（和风天气 / open-meteo / 中国天气网 三级数据源）

- **深色模式**：手动开关，记住选择

- **检查更新**：设置面板里点「检查更新」，读取最新版本号；有新版会在 **App 内下载**（系统 DownloadManager），下载完成后自动弹出安装界面（不跳浏览器）

- **通知（系统更新）**：App 每次启动静默检查 `version.json`，发现新版本时课表页「🔔 通知」按钮亮小红点；通知页显示新版本、更新说明与「立即更新」（App 内下载并安装），进入通知页后红点消失

- **一键评教**：课表页底部「📝 一键评教」大按钮，用已保存的教务账号登录，列出待评课程；课程前有复选框，**默认不勾选，自己勾选要评哪几门**（可「全选待评 / 清空选择」）；评语可自己写或点「AI 评价」从 24 条离线模板随机生成（连续两次不重复），一键把选中课程的所有指标填满分并提交



## 📱 安装



下载 [Release 中的 APK](https://github.com/566636665/ClassReminder/releases/latest)（当前 v5.4），或直接下载 [dist/ClassReminder.apk](dist/ClassReminder.apk)，也可自行构建（见下方）。



## 🚀 使用



1. 打开 App →「⚙ 设置」

2. 填写教务系统 **学号 / 密码** → 点「保存并同步课表」（首次同步约 15–20 秒）

3. 可选配置：

   - **学习通账号 / 密码**：用于「📚 学习通」作业列表

   - **和风天气 Key + Host**：在 [console.qweather.com](https://console.qweather.com) 免费申请，用于精确到小时的下雨预警（不填也能用备用数据源）

4. 顶部「🔄 刷新」可在学校改课表后手动重新同步



## 🔒 隐私



- 账号、密码、课表数据只保存在本机（SharedPreferences），不会上传到任何服务器

- 源码中不包含任何账号密码或 API Key，需自行在设置中填写

- 网络请求直连学校教务系统 / 学习通 / 天气服务，无第三方中转



## 📥 权限



| 权限 | 用途 |

|---|---|

| INTERNET / ACCESS_NETWORK_STATE | 同步课表、查成绩、查天气 |

| POST_NOTIFICATIONS | 上课提醒、下雨提醒 |

| SCHEDULE_EXACT_ALARM | 准时提醒 |

| RECEIVE_BOOT_COMPLETED | 重启后恢复提醒 |

| WAKE_LOCK | 提醒触发时唤醒 |

| REQUEST_INSTALL_PACKAGES | App 内下载更新后安装新版 APK |



## 🛠️ 构建



无需 Gradle，脚本直接调用 aapt2 / javac / d8 / zipalign / apksigner：



```bash

# 依赖：Android SDK（build-tools 35.0.0、platforms/android-34）、JDK 17+、Python 3、Git Bash

ANDROID_SDK=/path/to/android-sdk JAVA_HOME=/path/to/jdk bash build.sh

```



输出 `dist/ClassReminder.apk`。首次构建会在项目根目录生成 `release.keystore`（已在 `.gitignore` 中排除，不提交）。



## 📂 目录



```

src/com/hltz/classreminder/   源码（Java）

res/                          资源（图标、字符串）

AndroidManifest.xml

build.sh                      构建脚本

dist/ClassReminder.apk        构建产物

```



| 类 | 作用 |

|---|---|

| MainActivity | 主界面（课表网格、设置、同步） |

| ScheduleParser | 课表 HTML 解析 |

| LoginClient | 教务系统登录 / 课表 / 成绩接口 |

| ReminderScheduler / AlarmReceiver | 上课提醒调度 |

| ScoreActivity / ScoreParser | 成绩查询 |

| ChaoxingActivity / ChaoxingClient | 学习通作业列表 |

| WeatherClient / WeatherScheduler / WeatherReceiver | 下雨预警 |

| NoticeActivity | 系统更新通知（红点 / 立即更新） |

| EvaluationActivity / EvaluationClient | 一键评教 |

| Store | 本地存储 |



## ⚠️ 说明



- 教务系统 / 学习通接口可能随学校系统升级而变化，如有失效欢迎反馈

- 学习通作业状态通过页面特征判断（分数、我的答案、暂时保存、打回理由等），仅供参考

- 仅供个人学习使用



## CI / 治理



- CI（.github/workflows/ci.yml）：mojibake / Windows 保留名 / md 相对链接 三检查；tag 推送自动建 release＋附无根前缀源码 zip。

- 治理：CONTRIBUTING.md、issue/PR 模板。

- 注意：repo/CI 升级打 patch tag（如 v5.2.1）；App 功能升级才改 version.json 并附 APK。



## v5.2.2 升级

- CI 加 windows 矩阵、secret 扫描、version.json schema、shellcheck；release 附 checksums＋(如有)APK。

- dependabot(actions)、SECURITY.md、CODEOWNERS、tools/bump_version.py。

## v5.4 更新

- 新增系统更新通知：发现新版本时课表页「🔔 通知」按钮亮红点；通知页显示新版本、更新说明，点「立即更新」在 App 内下载并自动弹出安装；进入通知页视为已读，红点消失
- 学习通作业判定优化：已完成优先判定（打回后重新提交的作业算已完成）；反爬重试 4 次、间隔 2 秒
- 成绩规则优化：修复「课程性质」列覆盖课程名的解析 bug；新增总学分 / 加权平均分 / 平均绩点 / 不及格门数汇总，成绩颜色分级，课程名下显示性质与绩点
- 底部入口精简为「🔔 通知」+「📝 一键评教」，一键评教改为显眼大按钮
- 适配优化：课表内文字改为 dp 固定字号，节次时间两行显示，节次列加宽
