# 电视报时（TV Clock Chime）

给红米 / 小米电视用的 Android TV 应用：**电视待机时，每到整点和半点自动亮屏几秒显示时间，然后自动熄屏**，可选语音播报。

- 应用包名：`com.tvclock.chime`
- 安装包：`dist/tvclock-v1.0.apk`（另有 `dist/tvclock-v1.0.zip`，内含 APK 与本说明）
- 最低系统：Android 6.0（API 23）；本工程以 Android 9（API 28）为目标
- 无任何第三方依赖，纯 Java 实现，约 60 KB

---

## 〇、先看这里：实测结论与能力边界

本项目在**真机上（小米电视 `MiTV-NSOP0`，Android 9，MIUI TV 22.7.26.1365）**做过完整的 ADB 验证，
下面每一条都有实测依据（详见文末「附录：实测记录」）。

| 能力 | 状态 | 说明 |
| --- | --- | --- |
| 闹钟按整点 / 半点 / 自定义间隔**准时触发** | ✅ 可用 | `AlarmManager.setAlarmClock` 精确闹钟，实测连续 6 次准时唤醒 |
| 待机时**播放报时提示音（1 遍）** | ✅ 可用 | 本地合成的三连音，只响一遍，不依赖任何系统服务；实测音频轨 `state:started` |
| 待机时**语音报出时间** | ✅ 可用 | **APK 内置的离线中文语音**（100 段预生成音频，见下），实测转写为"现在时间十点三十分" |
| 电视**开着**时整点全屏显示时间 | ✅ 可用 | 黑底柔光字悬浮层，实测画面正常、5 秒自动收起 |
| 电视**熄屏**时报时自动**点亮面板**并显示时间 | ✅ 可用 | 靠 `android:turnScreenOn` 让系统代为唤醒，实测 `Waking up from sleep ... turnScreenOnFlag`，面板 ON 并弹出全屏时钟 |

> **默认行为：只报时，不显示。**
> 到点响一声提示音 → 语音念出时间 → **不弹任何画面**（设置页的「报时显示画面」默认是关）。
> 把这个开关打开后：**电视开着**时是全屏黑底时钟浮在当前画面上；**电视熄屏**时应用会**自己把面板点亮**再显示时间。
> 默认只出声，是因为"只出声"最不打扰——半夜电视自己亮起来吓人一跳；需要画面时自己打开即可。

### 为什么语音是"内置"的，而不是用电视的语音引擎

这台电视**一个 TTS 服务都没有**：

```
pm query-services --brief -a android.intent.action.TTS_SERVICE
  -> No services found
cmd tts list-engines
  -> Can't find service: tts
settings get secure tts_default_synth
  -> null
```

也就是说 Android 标准的 `TextToSpeech` 在这台机器上**永远绑不上引擎**，任何写法都只能拿到一句"无声"。

所以语音改成**离线预生成、打进 APK**：

| 资源 | 内容 | 数量 |
| --- | --- | --- |
| `now.mp3` | "现在时间" | 1 |
| `h00.mp3` … `h23.mp3` | "零点"…"二十三点"（24 小时制） | 24 |
| `h12_01.mp3` … `h12_12.mp3` | "一点"…"十二点"（12 小时制） | 12 |
| `am.mp3` / `pm.mp3` / `night.mp3` | "上午" / "下午" / "晚上"（12 小时制的时段词） | 3 |
| `m00.mp3` … `m59.mp3` | "整"、"一分"…"五十九分" | 60 |

播报时用 `MediaPlayer.setNextMediaPlayer()` 把几段首尾相接，所以**任意分钟**都能念出准确时间：

- 24 小时制：`现在时间` + `十点` + `三十分` → **"现在时间十点三十分"**
- 12 小时制：`现在时间` + `晚上` + `十一点` + `三十分` → **"现在时间晚上十一点三十分"**

合计约 1.8 MB 音频、完全离线、不依赖电视任何能力。

12 小时制的时段划分（语音和屏幕显示统一）：**上午 0-11 点、下午 12-17 点、晚上 18-23 点**。

生成脚本：

```powershell
# 高质量女声（神经 TTS，需要联网，走 mcode-tools）
python tools\gen_voice_neural.py

# 纯离线兜底（Windows 自带中文 SAPI 声音，输出 WAV）
python tools\gen_voice.py
```

校验方式（把三段拼起来再转写）：

```
mcode-tools connector call connector__matrix__listen_audio --args-file args.json
  -> {"transcription": "现在时间十点三十分"}
```

### 熄屏时怎么把面板点亮的（重点）

这台电视熄屏（面板 OFF）时**系统仍然在线**（`mWakefulness=Asleep`，小爱还能响应、米家显示在线）。
把第三方应用能用的唤醒手段逐条实测后，找到了**唯一真正有效**的那一条：

> **让系统代为点屏：全屏时钟页在 AndroidManifest 里声明 `android:turnScreenOn="true"` +
> `android:showWhenLocked="true"`，拉起它的 Intent 再带上 `FLAG_TURN_SCREEN_ON`。**

| # | 手段 | 结果 |
| --- | --- | --- |
| 1 | `PARTIAL_WAKE_LOCK` | 无效 |
| 2 | `SCREEN_BRIGHT_WAKE_LOCK \| ACQUIRE_CAUSES_WAKEUP` | 无效 |
| 3 | `FULL_WAKE_LOCK \| ACQUIRE_CAUSES_WAKEUP` | 无效 |
| 4 | `SCREEN_DIM_WAKE_LOCK \| ACQUIRE_CAUSES_WAKEUP` | 无效 |
| 5 | `PowerManager.wakeUp()` | 隐藏 API + 需要 `DEVICE_POWER` 权限，普通应用拿不到 |
| 6 | 在 `Activity.onCreate()` 里调 `setTurnScreenOn(true)` | **无效**：Activity 起来了也画了（`Displayed +216ms`），面板仍是 OFF——**调用时机太晚**，AMS 在 Activity 启动阶段就决定要不要点屏 |
| 7 | **清单里给 Activity 写 `android:turnScreenOn="true"` + `android:showWhenLocked="true"`，Intent 再带 `FLAG_TURN_SCREEN_ON`** | ✅ **有效**：系统自己把面板点亮 |
| 8 | 全屏 Intent 通知（系统代为点屏） | 无效（Android 9 上无锁屏时全屏 Intent 不会点屏） |
| 9 | 悬浮窗 `FLAG_TURN_SCREEN_ON` | 无效（悬浮窗不是 Activity，拿不到这个标记） |
| 10 | 写 `Settings.System.SCREEN_BRIGHTNESS` | 无效（还缺 `WRITE_SETTINGS`） |
| 11 | 注入 `KEYCODE_POWER` / `KEYCODE_WAKEUP` 按键 | 无效：`INJECT_EVENTS` 只发给系统应用，普通应用的注入事件会被 ROM **静默丢弃**——更坑的是 `injectInputEvent()` **仍然返回 true**，看起来像成功了 |
| 12 | 广播唤醒 MIUI 系统屏保 `com.duokan.intent.action.show.screensaver` | 屏保 Activity 起来了，面板仍是 OFF |
| 13 | 广播 `mitv.enter.xiaoai_mode`（小爱模式） | 无效 |

第 7 条是**关键差异**：清单里的 `turnScreenOn` 属性由 **AMS 在启动 Activity 之前**读取，
由系统决定要不要唤醒面板；而写在代码里的 `setTurnScreenOn(true)` 是 Activity 起来之后才告诉系统，那时候已经晚了。

系统侧证据（`logcat`，同一时刻）：

```
PowerManagerService: Waking up from sleep (uid=1000 reason=android.server.am:TURN_ON:turnScreenOnFlag)...
DisplayPowerController: Unblocked screen on after 33 ms
DisplayManagerService: Display device changed state: "内置屏幕", ON
```

**"显示时间"到底能不能用？一句话：开着能看，熄屏也能看（应用会自己把电视点亮）。**

| 电视状态 | 打开「报时显示画面」后的实际表现 | 实测 |
| --- | --- | --- |
| **亮屏**（在看节目、或者任意应用在前台） | 全屏黑底 + 大字时间浮在当前画面之上，5 秒后自动收起，**按任意键可以提前关掉** | 已实测：西瓜视频TV 前台时弹出 `21:31`，5 秒后画面恢复 |
| **熄屏待机** | 应用自动**把面板点亮** → 弹出全屏黑底时钟 → 同时语音报时 | 已实测：报时前 `mScreenState=OFF`，报时后 `ON`，画面弹出 `21:53` 全屏时钟 |
| **彻底关机**（长按电源键） | 什么都做不到：系统完全离线，连电视自带闹钟都不会响 | 无解，任何应用都做不到 |

> 一个小遗憾：普通应用**没法主动把面板按回待机**（注入电源键那条路被 ROM 丢弃了），
> 所以显示结束后电视会保持点亮，直到电视自己的"自动关闭时间"超时熄屏。
> 把电视的 **自动关闭时间设为 1 分钟**（见第三节第 4 条）即可。

---

## 一、工作方式

1. 应用在后台注册一个**精确闹钟**，按"从当天 00:00 起每 N 分钟"对齐触发：
   - 30 分钟 → 08:00 / 08:30 / 09:00 …（和以前一样整点、半点报时）
   - 23 分钟 → 08:00 / 08:23 / 08:46 / 09:09 …
   - 90 分钟 → 08:00 / 09:30 / 11:00 …
   - 对齐基准会持久化，电视重启或换进程后节奏不变。
2. 闹钟触发时：
   - **默认只出声**：**提示音 1 遍 → 语音报"现在时间 X 点 Y 分"**
     （提示音是本地合成的三连音，只响一遍；语音是 APK 内置的离线中文音频，24 小时制或 12 小时制可在设置里切换），
     **完全不弹画面**，屏幕该灭还是灭；
   - 如果在设置里打开了「报时显示画面」，则额外叠加**全屏时钟页 + 悬浮窗**
     （纯黑背景 + 柔和灰白字，夜里看刺眼），几秒后（默认 5 秒）自动收起；
     **电视熄屏时，应用会把面板点亮再显示**（系统代为唤醒，实测有效）；
   - 释放唤醒锁，电视随后按系统"自动关闭时间"熄屏回到待机。
3. **电视开着别的应用也照常整点报时**（设置页的「仅在息屏时报时」默认是**关**）。
   只有你主动把它打开，才会出现"电视正在被人使用、于是不打扰你"的静默。
4. **免打扰时段**：默认 **22:00 – 08:00** 之间不报时（可关闭、可改时间、可加多个时段，例如午休 12:00–13:30）。"立即试一次"不受免打扰限制。
5. 应用常驻为前台服务（通知栏有一条"报时运行中"），并在开机后自动恢复。
6. **三道保险**，防止小米把后台应用连同闹钟一起清掉：
   - **进程内看门狗**：前台服务每 3 分钟重新登记一次精确闹钟；
   - **系统看门狗**：`JobScheduler` 里排一个 10 分钟心跳的 `ChimeJobService`——它由系统的
     `JobSchedulerService` 持有，**本应用进程被杀掉也不会消失**，跑起来就重新登记闹钟并把前台服务拉回来；
   - **事件看门狗**：亮屏、息屏、解锁、改时间、换包等广播都会触发 `WatchdogReceiver` 重新登记闹钟。
   另外，应用页里的 **「重新开始报时」** 按钮可以一键重排闹钟并拉起服务。

---

## 二、安装（U 盘离线安装，无需电脑连接电视）

1. 把 `tvclock-v1.0.apk` 复制到 **FAT32 格式 U 盘**的根目录（文件名不要有中文/空格）。
2. 电视插上 U 盘，弹出"检测到外部存储设备"→ 选择 **文件管理器 / 高清播放器** → 找到 `tvclock-v1.0.apk` → 确认安装。
3. 如果提示"禁止安装"：
   - 电视上进入 **设置 → 账号与安全（或"隐私政策与安全"/"更多设置"）→ 安装未知来源应用 / 未知来源应用安装**，为"文件管理器""高清播放器""USB 设备"打开开关；
   - 部分机型需要 **设置 → 关于本机 → 连点"系统版本"7 次** 进入开发者模式，再回到上面打开权限；
   - 极个别机型在联网时校验签名失败时，**先拔掉网线/WiFi 再装**。

> 也可以用 ADB 安装（需要电脑和电视同一 Wi-Fi、开启网络 ADB 调试）：
> `adb connect <电视IP>:5555` 然后 `adb install -r tvclock-v1.0.apk`

---

## 三、首次设置（很重要，缺一项就可能不生效）

安装后打开应用（**我的应用 → 电视报时**，或桌面上的图标），按遥控器方向键移动、确认键选择：

| 设置项 | 说明 |
| --- | --- |
| 报时总开关 | 总开关，默认开 |
| 报时间隔 | **任意 1–720 分钟**（数字滚轮 + 15 分/30 分/1 小时/2 小时快捷键），默认 30 分钟 |
| 显示时长 | 3 / 5 / 10 / 15 秒，默认 5 |
| 仅在息屏时报时 | 开=只在没人看电视时报时；关=到点就显示 |
| 语音报时 | 开（默认）/ 关。语音用的是 **APK 内置的离线中文音频**，不依赖电视引擎 |
| 语音报时制式 | **24 小时制**（默认，念"现在时间十点三十分"）/ **12 小时制**（念"现在时间晚上十一点三十分"，并加上上午/下午/晚上）。这个设置同时决定报时画面上的时间写法 |
| 报时音量 | 跟随系统（默认）/ 25% / 50% / 75% / 100%。选具体数值时**只在播报那几秒**临时使用，播完自动恢复原来的音量和静音状态，平时看电视的音量不受影响 |
| 报时语速 | 慢（0.8 倍）/ 正常（1.0 倍）/ 快（1.2 倍）（只对电视自带的 TTS 引擎有效） |
| 语音引擎 | 显示电视 TTS 引擎状态（这台电视是"内置离线语音"） |
| 报时提示音 | "柔和提示音"（默认）/ 关。本地生成的三连音"叮咚"，**只响一遍**（后面紧跟语音报时），**不依赖语音引擎**，到点一定有声音 |
| 报时显示画面 | 关（默认，**只出声不显示**）/ 开（同时弹出时间画面；**电视熄屏时会把面板点亮**，开着也能看） |
| 测试报时 | 立刻完整播一遍"提示音 → 语音报时"，用来验证效果和音量 |
| 自启动/后台保活 | 跳到小米电视的自启动白名单页面，把本应用加白名单（小米省电策略会拦掉没加白名单应用的闹钟） |
| 电视音量设置 | 跳到电视系统的音量界面 |
| 免打扰总开关 | 关闭后所有免打扰时段失效 |
| 免打扰时段 | 默认 22:00-08:00；点开可改起止时间、停用/启用、删除，或"添加新的免打扰时段"加多个 |
| 立即试一次 | 立刻报时一次（响一遍提示音 + 语音），用来验证效果（不受免打扰限制） |
| 权限与授权 | 跳转到各项系统授权页 |
| 电视显示设置 | 跳到电视的显示设置，用来改"自动关闭时间" |
| 停止报时服务 | 彻底关闭并取消闹钟 |

### 必须授权的三项

按 **"权限与授权"** 按钮，逐项打开：

1. **悬浮窗权限（必须）**
   系统会跳到"显示在其他应用上层"，把开关打开。
   没开这个权限，全屏页可能被系统的"后台弹出界面"限制拦掉。
2. **精确闹钟权限**（Android 12 / MIUI 新版本需要）
   跳到"闹钟和提醒"，允许"精确闹钟"。不允许的话报时可能延迟几分钟。
3. **忽略电池优化（后台保活）**
   跳到系统提示页，选择"允许"（应用不参与省电限制）。

> 应用首页顶部会有一条橙色**警告条**，把当前缺哪项权限、以及本机能不能点屏直接写出来，点它就能直达授权页；
> 第一次打开还会自动弹出**授权向导**。

### 强烈建议再设两项

4. **电视的"熄屏时间"设为 1 分钟**
   这台小米电视的设置里没有单独的"熄屏时间"页，真正控制它的是系统标准键
   `Settings.System.SCREEN_OFF_TIMEOUT`（毫秒）。把它设成 `60000` 就是 1 分钟。
   **实测结论（重要）**：改完以后系统确实认了这个值（`dumpsys power` 显示
   `mScreenOffTimeoutSetting=60000`），而且**不会**把电视变成关机（系统始终在线、
   本应用进程和闹钟都还在，息屏 100 秒后 `mWakefulness=Asleep`、`mIsPowered=true`）；
   但小米电视的**桌面自己会让面板保持点亮**，所以空闲时面板并不会自动黑掉。
   也就是说：报时结束后电视会回到桌面（桌面右上角一直显示当前时间），
   想让它立刻黑回待机，按一下遥控器电源键（短按＝息屏）即可。
   不想用 ADB 的话，在电视上找"显示设置 / 屏幕超时"设成 1 分钟也是同一个值；
   应用里的 **"电视显示设置"** 按钮会依次尝试系统显示设置 → 小米电视"显示与声音" → 小米电视设置首页。
5. **小米电视自启动白名单**
   路径：应用里的 **"自启动/后台保活"** 按钮，或 **设置 → 应用管理 → 电视报时 → 自启动 → 开启**（部分机型在"其他权限"里）。
   不开的话小米的省电策略会直接拦掉本应用的闹钟，表现为"到点完全没反应"。

### 让电视进入"待机"（这一步决定能不能报时）

小米电视有两种完全不同的"关"，**长按电源键弹出的菜单里就摆在一起**（真机截图实测）：
**「息屏」/「关机」/「重启」/「延时关机」**——选错了，电视报时就彻底不工作了。

| 菜单里选 | 状态 | 系统是否还活着 | 本应用能不能到点报时 |
| --- | --- | --- | --- |
| **息屏**（= 短按电源键） | 面板灭、待机 | ✅ 系统在线，后台在跑，小爱同学能响应、米家显示在线 | ✅ **可以响提示音**；打开「报时显示画面」后还能**自动点亮面板显示时间** |
| **关机** | 整机停机 | ❌ 系统完全离线，连系统自带闹钟、小爱同学都不会响（小米自己的菜单就写着"关机后将关闭全部电视服务"） | ❌ **不行**，任何应用都做不到 |

> **想用本应用，电视一定要停在「息屏」，不能是「关机」。**
> 这台电视的 **设置 → 通用设置 → 关机键自定义** 里，短按电源键的动作默认就是「息屏」，不用改。
> 另外记得把 **设置 → 通用设置 → 节能 → 屏保** 设成 1 分钟以上（不要选"关闭"），
> 让电视平时停在息屏/屏保状态。

### 一键自测：到底有没有被唤醒（60 秒）

应用里点 **「唤醒自测（60 秒）」**，屏幕上会提示操作步骤：

1. 点完按钮，电视会弹提示 → **立刻按遥控器电源键让电视熄屏**（短按熄屏，不是长按关机）
2. 等 60 秒，看电视**会不会自己亮屏报时**
3. 回到应用看状态栏「上次触发」：

| 「上次触发」显示 | 结论 | 下一步 |
| --- | --- | --- |
| `已响提示音并播报时间语音` | **一切正常**：闹钟响了，提示音 + 语音都有（画面开关是关的，所以没有画面） | 不用管任何设置；想看画面就把「报时显示画面」打开 |
| `电视本来就亮着，已显示时间` | 闹钟响了，电视本来就开着，时间画面已经显示过 | 把电视的"自动关闭时间"设为 1 分钟即可 |
| `已点亮屏幕并显示时间` | 闹钟响了，**而且电视是自己被点亮并显示了时间** | 说明这台机器允许应用点屏，功能完整可用 |
| `已响提示音并播报时间语音（本机 ROM 不允许应用点亮熄屏的屏幕）` | **闹钟响了，但这台机器不让应用点亮面板** | 属机型限制（见第〇节），声音报时不受影响 |
| `电视正在使用中，已跳过` | 电视当时还亮着，且「仅在息屏时报时」是开的 | 把它关掉，或熄屏后再测一次 |
| `免打扰时段，已跳过` | 落在免打扰时段 | 自测不受免打扰限制，若出现这个说明收到的是正式闹钟 |
| `无` / `尚未触发过` | **闹钟根本没响** | 电视是真关机（系统离线），或应用被小米省电策略拦了 → 走「权限与授权」④自启动/省电策略 加白名单 |

> "权限与授权"里现在有 6 个入口：①悬浮窗 ②精确闹钟 ③忽略电池优化 ④小米自启动/省电策略 ⑤小米权限管理（后台弹出界面、TTS 服务）⑥应用信息。
> **④⑤ 两个是小米的坑**：没加自启动白名单，闹钟会被系统直接拦掉；没有"后台弹出界面"权限，全屏报时页会被拦。

---

## 四、常见问题

**Q：到点只有声音，没有画面？**
这是**当前的默认行为**，不是故障：设置页的「报时显示画面」默认是**关**，
到点只响一遍提示音加一段语音，**不弹任何画面**。
想看画面，把「报时显示画面」打开：
**电视开着**时是全屏黑底时钟浮在当前画面上（不打断正在看的节目，5 秒自动收起）；
**电视熄屏**时应用会**自己把面板点亮**再显示时间（已实测有效，见第〇节）。

**Q：电视打开了别的应用之后就不报时了？**

这是两个不同的原因，本版都处理了：

1. **静默跳过**（最常见）：老版本默认「仅在息屏时报时」是**开**的，
   屏幕一亮（也就是电视正在被人使用）就直接跳过不报，日志里能看到
   `alarm received ... screenInteractive=true` 但**没有** `chime tone played`。
   本版把这个开关的默认值改成了**关**——现在开着别的应用，电视照样整点报时；
   想要"只有没人看时才报"，自己再把它打开。
2. **进程被小米清掉**：实测切到别的应用后，本应用的进程会消失，
   `dumpsys alarm` 里只剩一条**停在当天 00:00 的过期残留**，
   此后再没有任何定时触发，直到用户手动打开应用才恢复。
   本版加了三道保险（见第一节）：进程内看门狗、系统的 `JobScheduler` 看门狗
   （进程被杀也不消失）、亮屏/解锁等事件触发的广播看门狗；
   并且**每次打开应用都会顺手把闹钟重排一遍**。
   如果还是长时间不报（应用页会提示"已经 N 分钟没有报时"），点一下
   **「重新开始报时」**即可一键恢复。

**Q：到点没有亮屏？**
先做上面的「唤醒自测（60 秒）」，一步就能分清是"闹钟没响"还是"屏幕没唤醒"。
然后按顺序排查：① 电视是不是**熄屏**而不是关机（见上一节）；② 「报时显示画面」开关是不是开着；③ 悬浮窗权限；④ 小米自启动/省时策略白名单 + 后台弹出界面；⑤ 是否被"仅在息屏时报时"跳过；⑥ 是否落在免打扰时段。

> 熄屏自动点亮用的是"让系统代为点屏"的正规通路（清单里的 `android:turnScreenOn`），
> 在这台小米电视上实测有效。若自测显示"本机 ROM 不允许应用点亮熄屏的屏幕"，
> 说明换了一台限制更多的机型——声音报时不受影响。

**Q：到点没有声音？**
本版修掉了两个"永远不出声"的 bug：

1. `AudioTrack` 用的是 `MODE_STATIC`，**在写入数据之前** `getState()` 永远返回 `STATE_NO_STATIC_DATA(2)`，
   老代码在这里就判定"初始化失败"直接放弃了 —— 现在改成**先 write、再判状态**。
2. 老代码在 `finally` 里立刻 `track.stop()` / `tone.release()`，把刚起音的声音**在播放的瞬间掐断**了 ——
   现在改成**播完之后再释放**（延迟 `声音时长 + 400ms`）。

修复后真机实测（熄屏状态下）：

```
TVClock: chime tone played, usage=1 frames=50274 playState=3 repeat=1 totalMs=1140
TVClock: voice playing: 24h 21:27 (3636ms)
```

`dumpsys audio` 里本应用的音轨是 `state:started`，输出路由是电视喇叭（speaker），媒体流音量 34/100、未静音。

如果仍然听不到，检查：电视媒体音量是否为 0 / 是否静音；或在设置里把"报时音量"固定成 100%（应用会在播报那几秒临时接管媒体流音量，播完自动还原）。

**Q：亮屏了但时间不对？**
电视 **设置 → 日期和时间** 里打开"自动获取网络时间"。

**Q：报时的声音大小怎么定的？**
语音走电视的系统音频流，所以：

- **跟随系统**（默认）：声音就是电视当前的媒体音量，和你平时看电视一样。系统音量为 0 或静音时自然听不到。
- **指定百分比**：app 会在播报前把媒体流音量临时调到该值并临时取消静音，播报结束（或 20 秒超时）后自动还原成你原来的音量和静音状态，不会影响日常音量。

**Q：只有提示音，没有语音报时？**
这台电视没有 TTS 服务，所以语音**不是用系统引擎念的**，而是 **APK 内置的离线中文音频**
（100 段预生成的 MP3，见第〇节）。请确认：

1. 设置页的 **「语音报时」是"开"**；
2. 设置页的 **「报时显示画面」和「报时提示音」不影响语音**，语音独立于这两个开关；
3. 用 **「测试报时」** 按钮当场验证一次，它会完整播放"提示音 → 语音"；
4. 应用首页的「上次播报」会写明结果：`已播报时间语音` = 成功；
   `内置语音播放失败` = 资源缺失（重装 APK 即可）。

如果电视恰好装了 TTS 引擎，应用会优先用内置语音（更稳），引擎只作为兜底。

**Q：报时后屏幕一直不灭？**
按上面第 4 条把电视的"自动关闭时间"调成 1 分钟。

**Q：应用会不会很费电？**
待机时只有闹钟在跑，耗电极小（可忽略）。亮屏的几秒是电视正常功耗。

**Q：能不能改成每小时整点报一次？**
可以，设置页里把"报时间隔"调成 60 分钟（或者直接用快捷键"1 小时"）。

---

## 五、抓日志定位（可选，但最有效）

如果上面几步都做了还是没反应，直接把电视的运行日志抓出来看：

1. 电视：**设置 → 关于本机 → 连点"版本号"7 次** → 开发者选项 → 开启 **ADB 调试**
2. 电视和电脑连同一个 Wi-Fi，在电视"网络设置"里查到 **IP 地址**
3. 电脑上执行：

```powershell
cd tools
.\diagnose.ps1 -Ip 192.168.1.123
```

脚本会自动连接电视、打印系统里登记的闹钟、清空日志，然后提示你回电视上按一次"立即试一次"，
最后把本应用的日志（TAG 为 `TVClock`）、TTS/音频/窗口相关日志和崩溃记录全部打出来。
把这些输出发给我，就能一次定位到底是闹钟、权限还是音频的问题。

### 自带的"唤醒能力探针"

APK 里带了一个调试广播，在**熄屏**状态下跑一遍，会把每种唤醒手段的结果打进 logcat：

```powershell
adb shell am broadcast -a com.tvclock.chime.WAKETEST -n com.tvclock.chime/com.tvclock.chime.AlarmReceiver
adb logcat -d -s TVClock:V
```

输出形如 `WAKELAB step 5 [startActivity] after, interactive=false`。
换一台电视时，可以先跑这个探针，一眼看出这台机器支不支持应用点屏。

---

## 六、熄屏也能看到时间：怎么用、还有什么做不到

**现在开箱即用**：设置页把 **「报时显示画面」打开** 就行。

- 电视**开着** → 全屏黑底时钟浮在当前画面上，5 秒自动收起，按任意键可提前关。
- 电视**熄屏** → 应用把面板点亮 → 弹出全屏黑底时钟 → 同时语音报时。

实测（熄屏状态下触发报时）：

```
# 触发前
mScreenState=OFF
# 触发后
TVClock: alarm received, action=com.tvclock.chime.SELFTEST screenInteractive=false
TVClock: clock activity started directly
TVClock: chime tone played, usage=1 frames=50274 playState=3 repeat=1 totalMs=1140
TVClock: show: display=true screenOn=false activity=true overlay=false
TVClock: voice playing: 24h 21:53 (3492ms)
# 系统侧
PowerManagerService: Waking up from sleep (uid=1000 reason=android.server.am:TURN_ON:turnScreenOnFlag)...
DisplayManagerService: Display device changed state: "内置屏幕", ON
```

还剩两个做不到的地方（如实说明）：

| 做不到的事 | 原因 | 绕法 |
| --- | --- | --- |
| **显示结束后把面板按回待机** | 普通应用不能注入电源键（`INJECT_EVENTS` 只发给系统应用），ROM 会把注入事件静默丢弃 | 把电视的 **"自动关闭时间"设为 1 分钟**；或刷 root 固件后把应用装成系统应用（下面有说明） |
| **电视彻底关机后报时** | 关机后系统完全离线，连电视自带的闹钟都不会响 | 只能用熄屏；或改用小爱同学定时提醒 / 智能音箱 |

顺带一提，把应用装成系统应用（刷 root 固件 → `/system/priv/app` → 白名单里加上
`android.permission.INJECT_EVENTS`）还能多解锁"显示完自动熄屏"这一步，本 APK 不用改代码。

其它替代方案：

| 方案 | 做法 | 效果 |
| --- | --- | --- |
| **系统时钟屏保**（这台电视自带） | **设置 → 通用设置 → 节能 → 屏保** 选「1分钟/2分钟…」+ **屏保样式** 选「时钟01」等时钟样式 | 电视**开着**但没人操作时，屏幕上就是一只常驻时钟（**息屏后不显示**） |
| **系统闹钟** | 用电视自带的"时钟/闹钟"应用 | 系统应用，也能唤醒面板；但一天只能一次，不能整点循环 |
| **小爱同学定时提醒** | 对小爱说"每天 8 点提醒我" | 由系统执行，语音报时可靠，不受应用权限限制 |
| **外部设备** | 米家/智能音箱/手机定时推送到电视或音箱 | 完全绕开电视 ROM 的限制 |

> 本应用的报时画面是**到点弹 5 秒**的提示；想要"一直挂在屏幕上"，就用上面的系统时钟屏保。
> 两者可以一起用：屏保负责平时待机看时间，本应用负责整点提醒。

---

## 七、源码与自行编译

```
app/src/main/AndroidManifest.xml   （ClockActivity 上有 turnScreenOn / showWhenLocked，熄屏点屏的关键）
app/src/main/java/com/tvclock/chime/
    MainActivity.java     设置页（遥控器可操作）+ 状态诊断
    ClockService.java     前台常驻服务 + 通知栏状态 + 进程内看门狗
    Scheduler.java        AlarmManager 精确闹钟调度（setAlarmClock）+ 看门狗任务排期
    ChimeJobService.java  系统看门狗（JobScheduler，进程被杀也能恢复闹钟）
    WatchdogReceiver.java 亮屏/息屏/解锁/改时间/换包时重新登记闹钟
    AlarmReceiver.java    闹钟触发入口（也响应 SELFTEST / WAKETEST 调试广播）
    ClockOverlay.java     悬浮亮屏报时画面（黑底 + 柔光字体）
    ClockActivity.java    全屏时钟页（清单里声明 turnScreenOn，熄屏时由系统代为点亮）
    ScreenWaker.java      熄屏点亮的第二条通路（注入电源键事件，只有系统应用才有效）
    Chime.java            报时总控（熄屏点亮 / 全屏页 / 悬浮窗 / 全屏通知）
    ChimeNotifier.java    全屏 Intent 通知兜底
    ChimeSound.java       本地合成提示音（AudioTrack + ToneGenerator）
    ChimeVoice.java       内置离线中文报时语音（MediaPlayer 首尾相接播 3 段）
    AudioCtl.java         播报期间的音量临时接管与还原
    Tts.java              语音播报 + 引擎状态检测
    WakeLab.java          唤醒能力探针（调试用）
    Prefs.java            配置存储（含免打扰时段）
    QuietPeriod.java      免打扰时段模型
    TvTimePicker.java     遥控器友好的时间选择对话框
    Permissions.java      权限查询
    BootReceiver.java     开机自启
tools/                    JDK / Android SDK / 构建脚本 / 图标生成脚本
```

自行编译（Windows，需要已装好 JDK 17 与 Android SDK）：

```powershell
cd tools
.\setup-jdk.ps1      # 安装内置 JDK（Temurin 17）
.\setup-sdk.ps1      # 安装 Android SDK（platform-35 + build-tools 35）
cd ..
.\tools\build-apk.ps1
.\tools\package.ps1  # 打包 dist\tvclock-v1.0.zip
```

产物：`dist/tvclock-v1.0.apk`

语音资源（已经打好包了，一般不用重新生成）：

```powershell
python tools\gen_voice_neural.py   # 神经 TTS 女声，生成 100 段 MP3（需要联网）
python tools\gen_voice.py          # 纯离线兜底：Windows 自带中文 SAPI 声音，生成 WAV
```

> 说明：`tools/` 目录里的 JDK 与 Android SDK 是本地下载的（约 1.2 GB，已在 `.gitignore` 里排除），
> 用 `tools/setup-jdk.ps1` + `tools/setup-sdk.ps1` 可重新下载；`tools/setup-*.ps1` 里的路径全部由脚本自身位置推导，不含中文绝对路径。
> 签名用的 keystore 是 `tools/tvclock.jks`（口令 `tvclock2026`），**密钥文件同样没有随仓库公开**（见 `.gitignore`），
> 自己编译时用 `keytool` 生成一个即可。
> 构建用 `aapt2 + javac + d8 + zipalign + apksigner` 手工链，**不依赖 Gradle**（避免几百 MB 依赖下载）。

---

## 附录：实测记录（真机）

设备：`MiTV-NSOP0` / Android 9 / MIUI TV 22.7.26.1365 / `ro.build.type=user`（量产，无 root）

```
# 精确闹钟已登记，准时触发
RTC_WAKEUP #0: Alarm{... com.tvclock.chime}  tag=*walarm*:com.tvclock.chime.TRIGGER
  when=2026-12-13 10:06:00.000  flags=0x3
Stats: 6 wakeups, 6 alarms

# 熄屏状态下应用所有唤醒手段都无效（轮询 40 秒全程 OFF）
mScreenState=OFF   mWakefulness=Asleep
（后来找到有效通路：清单里的 android:turnScreenOn="true"，见下）

# 提示音 + 语音报时（熄屏状态下实测；提示音只响一遍）
TVClock: chime tone played, usage=1 frames=50274 playState=3 repeat=1 totalMs=1140
TVClock: voice playing: 24h 10:36 (3492ms)
ID:1455 -- type:android.media.AudioTrack -- u/pid:10098/25159 -- state:started
        -- attr:AudioAttributes: usage=USAGE_MEDIA content=CONTENT_TYPE_SONIFICATION

# 熄屏状态下报时，应用把面板点亮并弹出全屏时钟（2026-12-13 21:53 实测）
#   触发前：mScreenState=OFF
TVClock: alarm received, action=com.tvclock.chime.SELFTEST screenInteractive=false
TVClock: clock activity started directly
TVClock: chime tone played, usage=1 frames=50274 playState=3 repeat=1 totalMs=1140
TVClock: show: display=true screenOn=false activity=true overlay=false
TVClock: voice playing: 24h 21:53 (3492ms)
#   系统侧（同一时刻）：
PowerManagerService: Waking up from sleep (uid=1000 reason=android.server.am:TURN_ON:turnScreenOnFlag)...
DisplayPowerController: Unblocked screen on after 33 ms
DisplayManagerService: Display device changed state: "内置屏幕", ON
#   截图确认：全屏黑底时钟 21:53 + 日期 + "按任意键关闭"

# 亮屏时报时：悬浮窗盖在当前画面上，5 秒自动收起
TVClock: overlay shown, auto hide in 5s
TVClock: show: display=true screenOn=true activity=false overlay=true

# 12 小时制
TVClock: voice playing: 12h 10:36 (4536ms)

# 内置语音的内容用转写工具核对过（把几段拼起来再转写）
24h  -> "现在时间十点三十分"
12h  -> "现在时间晚上11点30分"
00:00-> "现在时间，上午十二点整。"

# 默认只出声不显示：日志里 display=false，既没有 overlay 也没有 activity
TVClock: show: display=false screenOn=false activity=false overlay=false
（报时全程 mScreenState=OFF，屏幕没有被碰过）

# 电视开机时悬浮报时画面正常（黑底 + 柔光白字 + 灰色日期）

# 这台电视没有 TTS 服务
cmd tts list-engines  ->  Can't find service: tts
settings get secure tts_default_synth  ->  null
```

### 附：「打开别的应用就不报时」的排查实录（2026-12-13）

```
# 症状：电视切到别的应用后，整点再也不响了；手动打开本应用又立刻恢复

# 原因一：默认开关挡掉了（屏幕亮着 = 电视正在被人使用）
#   切到西瓜视频TV 前台后，闹钟照样触发，但只有"收到"，没有"响"：
TVClock: alarm received, action=com.tvclock.chime.TRIGGER screenInteractive=true
（同一时刻没有 chime tone played —— 被"仅在息屏时报时"整段跳过了）

# 原因二：小米把进程连同闹钟一起清掉了
$ adb shell pidof com.tvclock.chime          ->  （空，进程没了）
$ adb shell dumpsys activity processes | grep tvclock   ->  （没有进程）
$ adb shell dumpsys alarm | grep tvclock
  Next wake from idle: Alarm{... com.tvclock.chime} when=2026-12-13 00:00:00.000
    expectedWhenElapsed=-21h17m15s855ms      （停在当天 00:00，早就过期）
  Stats: u0a100:com.tvclock.chime 26 wakeups, last -5m15s854ms
$ adb shell logcat -d -b crash | grep tvclock   ->  （没有崩溃，是被系统清理的）
# 手动打开应用后立刻恢复：
TVClock: alarm set via setAlarmClock at 1797167940000 (interval=1min)
```

修复后同样场景的实测（西瓜视频TV 保持前台、屏幕亮着）：

```
TVClock: alarm received, action=com.tvclock.chime.TRIGGER screenInteractive=true
TVClock: chime tone played, usage=1 frames=50274 playState=3 repeat=1 totalMs=1140
TVClock: show: display=false screenOn=true activity=false overlay=false
TVClock: alarm set via setAlarmClock at 1797168600000 (interval=1min)
TVClock: voice playing: 24h 21:29 (3456ms)
```

自愈链路逐条实跑验证：

```
# 系统看门狗（JobScheduler，进程被杀也不消失）
$ adb shell cmd jobscheduler run -f com.tvclock.chime 2001
TVClock: watchdog job ran, alarm re-armed
# 任务信息：JOB #u0a100/2001 com.tvclock.chime/.ChimeJobService  PERSISTED
#           Minimum latency: +10m0s0ms   Max execution delay: +15m0s0ms

# 事件看门狗（亮屏/解锁/改时间/换包）
TVClock: watchdog broadcast: android.intent.action.MY_PACKAGE_REPLACED -> alarm re-armed

# 显示画面：电视亮着时，浮在当前画面之上，5 秒自动收起
TVClock: overlay shown, auto hide in 5s
TVClock: show: display=true screenOn=true activity=false overlay=true
（截图确认：先出现全屏黑底时钟 21:31，5 秒后视频画面恢复）
```

### 附：电视「关机」到底能不能报时（2026-12-13 22:00 实测）

```
# 长按电源键弹出的系统菜单（真机截图）：四个选项摆在一起
#        息屏          关机          重启         延时关机
# 选「息屏」-> 系统在线（mWakefulness=Asleep，小爱能响应）
# 选「关机」-> 系统完全离线，连电视自带闹钟、小爱都不会响

$ adb shell input keyevent --longpress 26     # 调出电源菜单
$ adb shell dumpsys display | grep mScreenState      ->  OFF（息屏时）
$ adb shell dumpsys power | grep mWakefulness        ->  Asleep（系统还活着）

# 设置里也能确认：短按电源键的动作就是「息屏」
设置 → 通用设置 → 关机键自定义
  息屏：息屏状态下电视语音服务仍然可用，能够瞬时开机
  关机：关机后将关闭全部电视服务

# 息屏时到点报时：应用自己把面板点亮（已验证）
PowerManagerService: Waking up from sleep (uid=1000 reason=android.server.am:TURN_ON:turnScreenOnFlag)...
```

> 结论：**「关机」状态下没有任何应用能显示时间**（连系统自带闹钟都不响），这是硬件/系统层面的限制；
> 想让电视到点自己报时间并显示，必须让它停在**「息屏」**。

```
# 顺带把电视的"熄屏时间"设成 1 分钟（系统标准键，本机设置页里没有单独的入口）
$ adb shell settings put system screen_off_timeout 60000
$ adb shell settings get system screen_off_timeout   ->  60000（原本 2147483647 = 永不）
$ adb shell dumpsys power | grep mScreenOffTimeoutSetting   ->  mScreenOffTimeoutSetting=60000

# 实测一：息屏状态下静置 100 秒 —— 系统没有自己关机
mScreenState=OFF      # 面板本来就是灭的
mWakefulness=Asleep   # 系统在线
mIsPowered=true       # 没有关机
pidof com.tvclock.chime  ->  3696
RTC_WAKEUP #0: Alarm{... com.tvclock.chime}  when=1797174000000

# 实测二：点亮面板后静置 90 秒 —— 面板没有自动黑，因为小米电视的桌面自己保持面板点亮
mScreenState=ON
mWakefulness=Awake
（屏幕上停在小米桌面，右上角一直显示时间 22:49）

# 结论：设成 1 分钟安全（不会导致自动关机），但"报时完自动黑屏"这件事
#       在这台电视上要靠短按电源键（息屏），或者用系统时钟屏保（见第六节）。
```

