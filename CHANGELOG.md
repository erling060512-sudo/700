## v1.95 — 2026-12-12

- **电脑端双列点发音出声慢修复——预加载并发电脑端 6→4 给点读留连接、pending 抢跑现取、ready 数据被回收按现取（泰英，2026-12-12 电脑端实测反馈“双列视图的发音闪卡背诵，又是点了按钮要等很久，等半天才弹出来这个语音”，并定口径：问题主要影响电脑版、对手机端影响不大，就针对电脑版做一个比较好的修复；语音总口径：不管背诵、测验还是错题本，所有模块的语音都要出得快、以有助于学习为准，点读出声速度优先、预热给点读让路；本版先改 GitHub，空间同步随后与电脑端同步合并做）。** 根因（代码实锤）：①高档预加载并发上限 6 恰等于 Chrome 对单域名（dict.youdao.com）的 HTTP/1.1 连接上限，电脑视口大、预热总量大（3600px 观察器上下各 3600px + 前 60 词高档 + 低档每 500ms 补 24），6 路长期占满；点读只停低档在途、不停高档在途，点读请求成第 7 条连接，在浏览器网络层排队等预加载完成/2.5s 熔断——越预热越堵点读，这也是“又是”复发的原因（并发 4→6 是 v1.71 提的，没给点读留连接余量）。②点到的词正被预加载（pending）时，300ms 抢跑只播“已取好的下一路”，而预加载链只取所选口音、下一路几乎永远没取好，抢跑是摆设；pending 等满 2.5s 还直接降级本地机器声、不走下一路在线——本应最快的情况反而可能最慢。③缓存上限 600 个 ready 元素常驻，Chrome 回收不活跃媒体数据后，记着 ready 的元素 play() 要重新拉流、干等无提示。修法（有代价的只动电脑端，纯修 bug 的两端都修）：①预加载并发改按视口宽动态取——电脑端（≥1024px）4 路、手机端保持 6 路（APK 壳是手机宽，不变），pump/取音时现算，窗口拉宽拉窄、旋转自适应（在途的取完为止，不强停）；给点读 + 300ms 抢跑留 2 条连接，代价是电脑端预热稍慢。②pending 分支 300ms 没出声就现取下一路并行抢跑（与 miss 现取同一套 race，先出声者胜、输的停掉不叠音，被停掉引起的 AbortError 不把缓存项毒成 failed），超时先走下一路在线、全部在线都失败才降级本地，不再 2.5s 直接机器声；失败路跳过时 fuseMs 透传，总熔断仍以点下去起算。③ready 命中但 readyState<3（数据已被回收）时删项按现取处理并触发抢跑；readyState≥3 照常直接播。④附带：abort 中止低档在途立即释放并发计数（延一拍 pump，点读先占连接），不等 2.5s 熔断定时器，settled 守卫防双减。验证：两段内联 JS 过 node --check；vm 探针跑现版真实 inline 脚本（假定时器 + 可控 Audio 桩模拟网络时序，沙箱进度）91/91 通过——电脑宽预加载在途上限 4、手机宽仍 6、拉宽拉窄现算自适应；闪卡卡片按钮/测验点读/错题本卡片按钮/短语按钮逐个验 pending 300ms 现取下一路抢跑、先出声者胜输的停掉、电脑端并发上限在各模块都生效；pending 先出声不抢跑、pending+抢跑路都挂住时在线试完才降级本地且只降级一次、pending 报错走下一路在线；readyState<3 现取+抢跑、readyState≥3 直接播；abort 低档立即释放+延一拍补位+晚到回调不双减；连读三遍三遍同速+打断干净；顶栏胶囊/手动锁定/切到闪卡深处不误收（v1.93）/滚动累计收展/跳转收起两宽回归；词库未动（813 词、26 天、related_words 703）。局限：桩里没有真实连接池与真实有道/百度音频，电脑上点读实际快多少以泰英实测为准（双列里连点几个没播过的词、测验自动读、错题本卡片按钮都试试；若有道实际走 HTTP/2 多路复用，连接排队这一条会减弱，但 pending 抢跑与 readyState 兜底两条纯 bug 修复照样受益）。未动范围：发音链顺序（有道所选口音→另一口音→百度→本地）与 2.5s 熔断、预热范围与队列容量（高档 128/低档 96）、缓存上限 600 与钉住规则、连读三遍/打断逻辑、顶栏全部（v1.94 呈现层）、滚动/锁定/切页签基准、闪卡默认双列、主题、测验/错题逻辑、词库（813 词、26 天）、存档格式与跨版本兼容、朗读短语按钮（对比度泰英已定先不动）、APK 壳、手机端预加载并发 6。只改 GitHub，空间同步随后与电脑端同步合并做。版本号：网页-only 升 v1.95（webVersion 1.95；apkVersionName 仍 1.87、apkVersionCode 仍 20，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.94 — 2026-12-12

- **电脑端同步成手机端的改动（泰英，2026-12-12 定“电脑端的也同步成手机端的改动”，并确认震动不加、帧率也加上；本版先改 GitHub，空间同步随后另行做）。** 口径：青灵 v1.58–v1.92 的顶栏改动大多只做了手机端（<1024px 媒体查询里），电脑端还是原蓝色实底顶栏、收起是栏内单独按钮、展开胶囊平时隐藏、美音/英音白框白小胶囊、帧率/震动开关隐藏、无离屏卡 content-visibility；滚动累计收/展、手动锁定、切页签基准同步（v1.93）、语音、闪卡默认双列、主题三档本来就是两端共用同一份代码，不用动。修法（只改呈现层 CSS 与删一个按钮，JS 一字未动）：①顶栏玻璃质感——把手机端那整块呈现规则（浅蓝渐变静态磨砂 + --frost-noise 噪点、描边/阴影/顶部高光、浅色玻璃深字、深色深玻璃浅字、标题/工具按钮/发音徽章/进度数字配色、留白收紧、徽章行右侧留 126px 避让胶囊、离屏卡 content-visibility）从 @media (max-width: 1023.98px) 提升为所有宽度生效，手机端规则一条未改、只是去掉了媒体查询外壳（html overflow-anchor 仍只手机端）；电脑端宽屏横向排布保留（标题左、工具右一行排开、max-w-6xl 居中列、分类通栏页签），只多一条工具行右侧避让：padding-right 用 clamp(0px, calc(700px - 50vw), 140px) 按视口宽算刚好避开右上角常驻胶囊的量，窄电脑留 140px、约 1400px 以上留 0，不留无谓空档。②收起/展开同一个常驻胶囊——#expand-header-fab 基础规则改常驻（visibility/opacity/transform 与手机端常驻态一致），电脑端栏内那个 hidden lg:flex 的单独收起按钮删除、无残留引用；同一元素、同一尺寸、同一位置（fixed 右上角），只换文案“收起顶栏 ▲ / 展开菜单 ▼”，文案同步逻辑（updateFabLabel）本来就是两端共用。③美音/英音改手机端配色——浅蓝玻璃框、深蓝小胶囊、白字选中态写进基础规则，删掉手机端配色覆盖块；深色配色随顶栏块提升到所有宽度（原只在手机端媒体查询里，电脑端深色之前是白框）；滑动逻辑不动。④帧率开关 #btn-fps 与帧率牌 #fps-badge 电脑端也显示——.fps-btn 胶囊样式与帧率牌样式/锚定（胶囊下沿 +6px、右对齐）随顶栏块提升，帧率牌默认 display:none、.show 才显示（与原手机端口径一致）；震动开关 #btn-haptics 电脑端保持隐藏（泰英明确说震动不加），它与帧率共用 .fps-btn 类，用 @media (min-width: 1024px) 单独藏 #btn-haptics 分开处理，手机端帧率/震动都在。验证：两段内联 JS 与 v1.93 逐字节一致（本版零 JS 改动）并过 node --check；CSS 大括号配平；vm 探针跑现版真实 inline 脚本（沙箱进度）回归顶栏逻辑——胶囊点按收/展与文案切换、滚动累计 24px 收/展、手动锁定、切到闪卡深处不误收（v1.93 回归）、jumpToTab 收起、词库 813 词/26 天/related_words 703 未动；CSS 媒体查询的实际渲染桩里验不了，改用源码规则核对（玻璃/胶囊常驻/美音英音配色/帧率显示/震动电脑端隐藏/手机端规则原样都在）。局限：真实电脑浏览器外观（玻璃质感、胶囊与工具行避让、宽屏排布）以泰英在电脑上实测为准。未动范围：滚动累计 24px 收/展与 80/40px 阈值、手动收起锁定、切页签基准同步、跳转收起、语音预加载全套、连读三遍、闪卡默认双列+localStorage、主题三档、测验/错题逻辑、词库（813 词、26 天）、存档格式与跨版本兼容、朗读短语按钮（对比度泰英已定先不动）、APK 壳、手机端全部现有行为。只改 GitHub，空间同步随后另行做。版本号：网页-only 升 v1.94（webVersion 1.94；apkVersionName 仍 1.87、apkVersionCode 仍 20，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.93 — 2026-12-11

- **点到分类 3（闪卡）顶栏不再自动收起（泰英，2026-12-11 反馈“从其他页面比如一二四五点到三的话，三会收上去，收上去是不对的；从三点到其他页面就不会出现这个问题”，并确认就这样修、空间把青灵的改动一起同步；本版先修 GitHub，空间同步随后另行做）。** 根因（代码实锤）：`switchTab()` 切页签时用 `window.scrollTo(0, tabScrollPos[tabId] || 0)` 恢复目标页签记住的滚动位置；分类 3 是闪卡、双列 813 张，记住的位置很深，从位置浅的其他页签点过去，`scrollY` 一下跳到几千 px，滚动监听算出的 `dy = currentY - lastScrollY` 是巨大正数，展开态下 `scrollAccumDown` 立刻 ≥24 且 `currentY > 80`，当场加 `header-hidden` 把顶栏收起——程序恢复位置被误当成用户往下猛滑。从分类 3 点到其他页签时目标位置浅、`dy` 为负或很小，所以不收。修法（只改 `switchTab()` 恢复位置后一处）：`scrollTo` 后立刻同步滚动基准——`lastScrollY = window.scrollY; scrollAccumDown = 0; scrollAccumUp = 0;`——切页签本身不算滑动，顶栏保持切之前的展开/收起状态；之后真往下累计滑 24px 才收起、往上累计滑 24px 才展开。验证：两段内联 JS 均过 `node --check`；vm 探针跑现版真实 inline 脚本（DOM/滚动事件/rAF 用桩模拟浏览器时序，沙箱进度）25/25 通过——顶栏展开、闪卡记住深位置 3000、从别的页签点到分类 3 后位置恢复到 3000 且顶栏不收起；真往下累计滑 24px 仍正常收起、往上累计滑 24px 仍正常展开；手动点收起后滑动/回顶部都不展开、点展开恢复；从闪卡深处切回顶部页签不收起；`jumpToTab` 跳转仍收起并落到顶部；词库未动（813 词、26 天、`related_words` 703）。局限：桩里 scroll 事件/rAF 是模拟的，真实手机上的顶栏手感以泰英实测为准（从 1/2/4/5 点到 3 看顶栏是不是不再收上去，再在 3 里往下/往上滑看收起展开是不是照常）。未动范围：手动点收起的锁定（`headerCollapsed`）、`jumpToTab` 跳转收起、滚动累计 24px 收起/展开与 80/40px 阈值、青灵的顶栏/语音/闪卡逻辑、词库（813 词、26 天）、存档格式与跨版本兼容、朗读短语按钮（对比度泰英已定先不动）、APK 壳（MainActivity.kt、build.gradle 未动）。只改 GitHub，空间同步随后另行做。版本号：网页-only 升 v1.93（webVersion 1.93；apkVersionName 仍 1.87、apkVersionCode 仍 20，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.92 — 2026-12-11

- **取消连读中间放慢 + 语音预加载全量跟当前页走 + 300ms 抢跑先出声（青灵，2026-12-11 改；泰英 2026-12-11 确认方案：①“读单词中间放慢速度，整个取消掉，一遍的语速就是一样的”；②“尽可能提前预加载、尽可能预加载更多，所有需要发音的都预加载，选到哪一天、滑到哪个页面就直接预热那个页面的词，点了直接跳转出声”；③“加载还是没有达到快速出声的效果，提前加载好，点了之后就出声”）。** ①取消中间放慢（根因，代码实锤）：`speakTriple`（index.html，约 3446 行）三遍里第二遍调 `speakText(word, i === 1, ...)`，`isSlow=true` 时有道音频 `playbackRate` 0.55、本地 TTS `rate` 0.5，第二遍就是慢的。修法：三遍全调 `speakText(word, false, ...)`，三遍同一个正常语速；单独点“慢速跟读”按钮（直接调 `speakText(..., true)`）和“慢速精听”短语按钮（`speakPhraseSequenceFor(..., true)`）是泰英明确点的慢读，不受影响，照常慢。②预加载全量跟当前页走：`warmupTodayVoice` 从“当天闪卡表前 30 + 错题前 20”改成当天选的那组词整表 + 错题本前 100（高档），钉住前 60 + 错题前 100；新增 `warmupVisibleFlashWords(list)`——选到哪一天、滑到哪个页面就直接预热那个页面的词，当前页前 12 个提到队首，挂钩四处——换天/换搜索（`renderFlashCards` 筛选变化时）、切回闪卡页（`switchTab`）、换口音（`setAccent` 按新口音补取整组）、切后台回来（`resumeVoicePreloads`）；双列进屏一张、后面 8 张一起预热（v1.89 的 4 张→8 张），单张当前 + 12 张（v1.89 的 +7 张→+12 张）；测验题库范围确定的轮次先取前 80 个词（v1.89 的 40→80）。③前 60 + 后台慢慢补（冒烟测试抓到的真问题）：默认筛选是“全部”813 词，一次全进高档队会把队撑爆（高档队 cap 128，挤掉的是队首最先要点的词），后面针对性的预热也被堵住——冒烟复现：换天后 Day 2 的词 300ms 内只取到 12 个（被提到队首的前 12 个），启动预热 2.5 秒只取到 356/813 个。修法：前 60 个走高档马上取，剩下的走低档、每次 24 个慢慢补（`startRestWarmup`，只在低档队不忙 <24 个排队时才补，永远不抢当前页的词），换页/换天时新列表直接接管游标；队 cap 跟着放宽——缓存 `AUDIO_CACHE_MAX` 400→600、高档队 64→128、低档队 64→96，并发仍 6 路不动。④300ms 抢跑先出声（发音链顺序与 2.5s 熔断不动）：点下去先播缓存（已有行为），缓存没有才现取；现取的这一路 300ms 还没出声就并行起下一路，先出声的赢、输的停掉（`race`：`winner/started/fellBack/timer/directKeys`，赢家登记、输家在 `markOnlineSuccess/markBaiduSuccess`、超时、`onended`、`onFatal` 里停掉并让出赢家，播中出错的赢家也让位），抢跑那路的 fuse 只剩 2200ms、总熔断仍以点下去那一刻起算（各路超时里 `fellBack` 防重复降级本地）；在途预加载那路 300ms 没出声，后面哪路已取好就先播哪路（pending 分支 `earlyTimer`，在途那支先停掉、别等它取完又叠上来）；同一路重复进 `tryRung` 不再重复取（`directKeys` 守卫）。验证：两段内联 JS 均过 `node --check`；CSS 大括号平衡；词库零差异（`word:` 集合与 v1.91 完全一致）；jsdom 冒烟（真实页面 + 可控延迟 FakeAudio，18/18 通过）——连读三遍 3 次全是正常语速（无 0.55 慢速）；现取抢跑：首选 1200ms、另一口音 60ms 时另一口音赢、只有 1 次出声、慢的那支被停掉；pending 分支抢跑：首选在途 5 秒、另一口音已取好时 300ms 后播另一口音、只有 1 次出声；换天 Day 2 的词 1000ms 内 32 个全取到；启动预热：前 60 个 2.5 秒内就绪、其余后台慢慢补（6.5 秒时 >200 个）；点缓存好的词直接播、不再新取；v1.91 回归——连读三遍中点新词的三遍、旧词只播 ≤1 次、新词正好 3 次，连读三遍中点单次读、旧词只播 ≤1 次、新词 1 次。局限：本机无真机、无 Android 构建环境，以泰英真机为准（连读三遍三遍语速是不是一样、点下去是不是立刻出声、滑到哪页哪页的词是不是都提前好了、换天后第一张是不是直接出声）。边界：测验 ALL 题库开题前抽不中词，仍无法提前预热，走开题整轮预载（v1.90 已说明）；失败过期重取那路同样有 300ms 抢跑。未动范围：发音链顺序（有道所选口音→有道另一口音→百度→本地）与 2.5s 熔断、词库（813 词、26 天）、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏、APK 壳（MainActivity.kt、build.gradle 未动）。只改 GitHub，空间版不由青灵负责同步。版本号：网页-only 升 v1.92（webVersion 1.92；apkVersionName 仍 1.87、apkVersionCode 仍 20，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.91 — 2026-12-11

- **连读三遍打断修干净 + 息屏/休眠/切后台/锁屏回来语音续上（青灵，2026-12-11 改；泰英 2026-12-11 追问两点：①点了第一个单词的连读三遍、立马点第二个或第四个单词的连读三遍，正在读的那个要停掉、只播新点的那个；②手机息屏休眠、切后台情况下的语音加载，回来要续上、正在播的不要卡死、不要重复播）。** ①打断（根因，代码实锤两处）：(a) `speakTriple`（index.html，约 3414 行）循环只 `await speakText` 的 Promise；新点按经 `stopAllAudio` 把旧 Promise 放行后，旧循环睡完 320ms 间隔就接着调 `speakText(旧词)`，把新点的词又停掉，两边循环你停我、我停你，来回切——单次读单词/慢速跟读直接调 `speakText`，同样会被旧三遍循环在 320ms 后盖掉；(b) 旧一次 `speakText` 的异步回调只看本地 `settled`、不认自己已过期：`fetchYoudaoAudio` 的 `onFatal→next()` 会给旧词续取下一路、`markOnlineSuccess/markBaiduSuccess` 会改徽章与缓存键、`playReadyAudio` 的播错回调与缓存 `pending` 分支的 `onPendingError→tryRung(i+1)` 会给旧词续取、熔断超时进 `fallbackLocalTTS` 会让旧词的本地机器声叠到新词上。修法（只改网页）：新增点读代次 `speakGeneration`（每次 `speakText` 入口递增）与三遍序列号 `tripleSeqToken`（每次 `speakTriple` 入口递增），`speakText` 加第 4 个参数 `owner`（`"triple"`/`"phrase"`/不传）；`finish`、`fallbackLocalTTS`、`markOnlineSuccess`、`markBaiduSuccess`、`playing` 认领、`onFatal`、`onPlayError`、`onPendingError` 八处回调先核对代次，过期就什么都不做（只把池对象放回对象池）；`speakTriple` 每遍开始、每遍播完、间隔睡完都核对序列号，不符就退出、不再读旧词；不是三遍循环里的一遍（单次读、慢速跟读、连读、测验自动读）调 `speakText` 时递增 `tripleSeqToken`，旧三遍循环同样退出；新三遍开始也递增 `phraseSeqToken`，让旧短语序列停下，短语序列自己的 `speakText` 调用改传 `owner "phrase"`（不自杀）。②后台续载（根因，代码实锤三处）：(a) v1.89 只接了 `visibilitychange/pagehide/pageshow`，有的机型/壳在息屏锁屏时只发 `freeze`（页面被冻结）或只丢 `blur`（Activity 失焦），回来时只发 `resume` 或 `focus`，不再补 `visibilitychange`，那几路就续不上；(b) v1.89 只续了“预加载”，没管“正在播”——系统息屏/切后台时会把 `<audio>` 按暂停，`onended` 永远不触发，`speakText` 的 Promise 永远等不到 resolve，连读三遍/顺序连读/短语序列全卡在当前词，本地 TTS 的 utterance 也可能在藏起期间被系统直接取消、同样没人放行；(c) 双列在快照过期（>30 分钟）后没有“当前活页重预热”这一路（观察器对已进屏的卡早已 unobserve，不会再触发），启动空闲预热（v1.90）若在后台没跑起来也没有补跑点。修法（只改网页）：`freeze` 存快照、`resume` 续上，`blur` 存快照、`focus` 在“确实藏过”（新增 `voiceWasBackgrounded` 标记，`saveVoicePreloadSnapshot` 置起、`resumeVoicePreloads` 清掉）时才续上，`visibilitychange/pagehide/pageshow` 原样保留——save/resume 本身幂等（快照只记词、续载去重挡已 ready 的、在途 pending 只重启断掉的），多一路触发也不会重复播、重复取；新增 `resumeInterruptedPlayback()`（`resumeVoicePreloads` 末尾调，即所有回前台路的汇合点）：有正在等的发音、音频只是被按暂停且没播完，就对同一支音频调一次 `play()` 续播（不重新取、不重建、不从头播），播不起来（回来常被自动播放策略拦）就把等它的 Promise 放行、让循环走到下一句而不是卡死，音频已播完但结束回调被吞了同样放行；本地 TTS 在播（新增 `ttsSpeakingNow` 标记，因 TTS 期间 `currentAudioObj` 是上一路停掉的旧音频、不能碰）时被按暂停就 `speechSynthesis.resume()`，被取消了（既没在说也没排队）也放行；`resumeVoicePreloads` 里双列也按眼前这批词重预热（`collectResumeFlashWords`），并补跑一次 `warmupTodayVoice()`（一次性标志防重复）。验证：两段内联 JS 均过 `node --check`；CSS 大括号平衡；静态核对——三遍序列号三处核对在位、八处代次守卫在位、短语序列 `owner "phrase"` 在位、freeze/resume/blur/focus 四路监听在位、`resumeInterruptedPlayback` 三路分支（续播/放行/TTS）在位、双列重预热与预热补跑在位、发音链顺序与 2.5s 熔断无改动（只在回调入口加守卫，熔断时长与降级顺序一字未动）。局限：本机无真机、无 Android 构建环境，以泰英真机为准（词1连读三遍中点词2/词4的连读三遍、连读三遍中点单次读/慢速跟读、息屏/锁屏/切后台后回来再听正在播的那句与后几张的预加载是不是不断不重）。未动范围：发音链顺序（有道所选口音→有道另一口音→百度→本地）与 2.5s 熔断、词库（813 词、26 天）、存档格式与跨版本兼容、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏、APK 壳（MainActivity.kt、build.gradle 未动）。只改 GitHub，空间版不由青灵负责同步。版本号：网页-only 升 v1.91（webVersion 1.91；apkVersionName 仍 1.87、apkVersionCode 仍 20，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.90 — 2026-12-11

- **语音加载全体大优化：闪卡（单张/双列）、发音跟读、测验翻页点开就有声（青灵，2026-12-11 改；泰英 2026-12-11 要求“整体的语音加载都要优化，特别是翻页的时候，连了语音感觉又要多等一下，不管是闪卡还是发音还是测验，不管是双列还是单张，全体做一个大的优化，思考一下怎么样可以把语音加载得更好一些”）。** 思考结论——链路拆解（点按到出声经过的步骤）：①点按处理（speakText 入口，同步，约 0ms）；②缓存查键（`口音type|文本`，ready 直接放约 10-30ms；pending 就等在途那支取到能出声；miss 才现取）；③网络首字节（DNS/TLS 已有 preconnect；有道 dictvoice 一次往返 + 首段音频字节，弱网常 300ms-2s，是大头；2.5s 熔断后降级本地）；④解码（ready 判定已是 canplay，不等整段下完）；⑤播放（play() 在设 src 后立刻调，不等 canplay）。瓶颈（代码实锤）：①缓存未命中是主因——启动时没有任何整批预热，第一张卡的音频要等进页渲染才开始取；单张只在渲染时预热当前 + 下 7 张，连续快翻就追不上；测验 ALL 题库开题前定不了词，仍走开题预载；②高档队是 FIFO，新翻到的当前卡排在已划过的旧卡后面，要等旧卡取完才轮到；③tryRung 里失败短路写在 30 秒过期重试前面，过期重试那行是死代码——一次网络抖动失败后，所选口音这路在缓存被逐出之前永远跳过，只能走另一口音或百度；④每次点读/现取都 new 一个 Audio，高频点按时对象创建 + GC 抖动也算在账上；⑤并发 6 路已是单域名常规上限（有道、百度各一个域名），再加路数没用，只能靠优先级。修法（只改网页）：①启动/空闲整批预热当天要用的词——新增 `warmupTodayVoice()` + `scheduleTodayWarmup()`（DOMContentLoaded 后 requestIdleCallback，3s 超时兜底；不支持就 1.5s 后跑），当天闪卡表前 30 个词 + 错题本前 20 个词按所选口音走高档取好，并把它们的缓存键钉进 `audioPinnedKeys`（`evictAudioCache` 两遍逐出都跳过钉住的键，缓存满时最后才逐；钉住的最多约 50 条，缓存临时超上限一点也比把当天词逐掉、轮到又重取强）；②翻页/切题手指还没松开就开始取——单张 上一个/下一个与错题本单张按钮加 `onpointerdown="singleNavBoost(fn, dir)"`（比 click 早约 50-100ms，目标词进高档队首），测验“下一题”按钮加 `onpointerdown="quizNextBoost()"`（下一题起先取、当前题队首；nextQuizQuestion 里仍会再补一遍，去重挡掉）；单张渲染时当前卡单词再提一次队首，并新增 `pruneStaleFlashHiJobs(list, idx)` 清掉离当前卡 12 张开外、已翻过去的高档排队任务（只清闪卡表里的词、只在闪卡页，测验轮次回来时 warmupQuizAudio 会重新排队）；③音频对象池复用——新增 `acquirePooledAudio()` / `releasePooledAudio()`（闲置池上限 6 支），speakText 现取那条链（有道两路 + 百度）不再每次 new Audio，取到进缓存的归缓存管、不回池，失败/熔断/被打断才回池清 src 复用；预加载缓存里的 Audio 不动（ready 直接放）；④缓存命中率——换口音不再冷启动：`setAccent` 里按新口音补取当前闪卡窗口（当前 + 下 7 张）与测验当前题；⑤优先级与续载——当前要播的最高优先级（队首 + 旧卡清理），往后翻的次之，远处的最后；切后台/锁屏续载沿用 v1.89 快照思路扩大到错题本（`saveVoicePreloadSnapshot` 快照加错题本当前 8 个词，`resumeVoicePreloads` 回来续上）。验证：两段内联 JS 均过 `node --check`；CSS 大括号平衡；jsdom 冒烟（390px 视口，真实页面 + 模拟 canplay 结算，8/8 通过）——对象池释放后复用同一支 Audio、超量释放后仍可用、singleNavBoost/quizNextBoost/pruneStaleFlashHiJobs 不抛错、warmupTodayVoice 一次预热 22 条取音（src 16→38）、第二次调用是空操作、加载无致命报错。局限：本机无真机、无 Android 构建环境，以泰英真机为准（闪卡单张连续点“下一个”、双列往下翻、跟读、测验切题是不是点开就有声；切出锁屏回来再测还有没有声）。未动范围：发音链顺序（有道所选口音→有道另一口音→百度→本地）与 2.5s 熔断、词库（813 词、26 天）、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、APK 壳（MainActivity.kt、build.gradle 未动）。只改 GitHub，空间版不由青灵负责同步。版本号：网页-only 升 v1.90（webVersion 1.90；apkVersionName 仍 1.87、apkVersionCode 仍 20，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.89 — 2026-12-11

- **语音预加载再提前、量再加大，切后台/锁屏回来续上（青灵，2026-12-11 改；泰英 2026-12-11 要求继续优化提前加载，聚焦语音发音音频——有道人声优先那条链）。** ①测验提前到进页之前：新增 `warmupQuizAudio()`（index.html，`startQuizFromWords` 之前）+ `quizWarmupPool()`，触发点三处——测验页签按钮（`#nav-tab-quiz`）的 `onmouseenter/onpointerdown`、测验题库下拉按钮（`#quiz-bank-btn`）的 `onmouseenter/onpointerdown`、切回测验页时 `switchTab` 的已有本轮分支；题库范围确定的轮次（单天 DAY_N、顽固本 STUBBORN、高频错词 HIGH_RISK、当天错题 DAYWRONG_N、多选拼起来的范围）先取前 40 个词走高档、Q1 方向提到队首（开题就是把这池子词洗牌，全池都会考到；开题时 `startQuizFromWords` 会补全整轮）；已有本轮时把还没答的题从当前题起重新预热、提到队首。ALL 是全库随机抽 10 题，抽之前不知道抽到谁，提前定不了，仍走 v1.71 的“开题整轮预载 + Q1 提到队首”，这是本版明确留下的边界。②闪卡往后多备：单张当前 + 下 3 张 → 当前 + 下 7 张（`renderFlashCards` 单张分支）；双列观察器 `rootMargin` 2400px → 3600px（约提前三屏），卡进屏时后面 4 张卡的单词也一起预热；③连读往后多备：`runBatchSequence` 起始预热 6 张 → 10 张，滚动领先 `i+6` → `i+10`。④量往上加但不堵正在播的音频：缓存上限 `AUDIO_CACHE_MAX` 300 → 400，高档/低档队列上限 48 → 64，并发上限仍 6 路不动；新增 `isAudioPlayingNow()` + `scheduleIdlePreloadPump()`（`requestIdleCallback`，不支持就 120ms 后跑），低档（短语）只在没播音时填空闲位置，播音时最多只留 2 路慢慢补，播完/空闲就补上，不丢；高档（马上要读的单词）不受影响，本来就是下一句要播的。⑤切后台/锁屏/休眠回来续上：新增 `saveVoicePreloadSnapshot()` / `resumeVoicePreloads()` / `collectResumeFlashWords()`（`observeFlashCardsForPreload` 之后），`visibilitychange` 藏起与 `pagehide` 时把“回来接着预热哪几个词”存一份快照（localStorage 键 `zsb700_voice_preload_resume`，只记词、不记音频对象，不进 appState、不参与存档导出/导入，30 分钟内回来才认；闪卡记当前及后 7 张、双列记视口附近的卡，测验记还没答的题）；回来（`visibilitychange` 可见 / `pageshow` / 启动时也调一次）时只重启断掉的在途项——取了 3 秒以上、连能出声的数据都还没拿到的 pending 项才删掉重排（`startPreloadRung` 起给每项记了 `text/step/startedAt`；旧音频的熔断/报错回调里有“缓存里的已不是我”守卫，会自己结算、把并发计数还回去，不会多算一路），已 ready 的不动、刚开始取的也不动，再按快照 + 当前活页把词预热一遍（ready 的去重挡掉，不重复取），最后 `pumpPreloadQueue()` 把队里剩下的活续上；页面真被系统回收重载过，队列已空，快照就是续上的凭据。验证：两段内联 JS 均过 `node --check`；CSS 大括号平衡；静态核对——触发点三处在位、单张 +7 张/双列 3600px+后 4 张/连读 10 张在位、播音时低档只留 2 路与空闲调度在位、快照键与 `visibilitychange/pagehide/pageshow` 监听在位、词库与 2.5s 熔断无改动。局限：本机无真机、无 Android 构建环境，以泰英真机为准（进测验点开始是不是立刻有声；切出锁屏回来再测还有没有声；单张连续点“下一个”、双列往下翻、连读往后听是不是一直有声）。未动范围：发音链顺序（有道所选口音→有道另一口音→百度→本地）与 2.5s 熔断、词库（813 词、26 天）、存档格式与跨版本兼容、朗读短语按钮（对比度仍待泰英定夺）、测验/闪卡/错题逻辑、非语音预加载、APK 壳（MainActivity.kt、build.gradle 未动）。只改 GitHub，空间版不由青灵负责同步。版本号：网页-only 升 v1.89（webVersion 1.89；apkVersionName 仍 1.87、apkVersionCode 仍 20，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.88 — 2026-12-11

- **帧率牌修到紧挨着收起/展开胶囊（青灵，2026-12-11 改；泰英 2026-12-11 反馈“帧率没有挨着顶栏”）。** 根因（代码实锤，两处）：①v1.85 的 58px 是纸面算术，前提是胶囊顶 = 12px + 安全区、胶囊高 40px；但 App 里壳注入 `#expand-header-fab{top:0.75rem !important}`（MainActivity.kt 约 435 行）把胶囊顶钉死在 12px、去掉了安全区那一项，而牌子顶仍是 `calc(58px + env(safe-area-inset-top))`，两者不再共用同一条基线，安全区只要不为 0，牌子就比胶囊下沿多出一个安全区的距离，飘在胶囊下方几十 px 处，看着就是“没有挨着顶栏”；浏览器里没有壳注入，两边共用同一条 env()，gap 正好 6px，所以 v1.85 在浏览器里“验证通过”，到 App 上就失效（和 v1.62 岛在 App 与浏览器表现不一致是同一类坑）。②58px 本身也是硬编码：它假设胶囊高恒为 40px，但 40px 只在 Tailwind preflight 的 border-box 下才成立，文件里没有任何 `box-sizing` 规则，全靠 CDN 的 preflight；CDN 没加载上时 content-box 下胶囊高是 58px，牌子顶 58px 正好压住胶囊下沿 12px，重叠而不是挨着。修法（只改网页）：牌子不再用 top 算术，改成胶囊的子元素——`fpsBadge()` 里优先把牌子挂进 `#expand-header-fab`（找不到胶囊时才回退到 body），CSS 新增 `#expand-header-fab #fps-badge { position: absolute; top: calc(100% + 6px); right: 0; }`，牌子永远在胶囊下沿 6px 处、右对齐；壳的 !important、安全区、border-box 与否、字体缩放都影响不到它（胶囊是 `position: fixed`，是已定位祖先；牌子 `pointer-events: none`，不挡胶囊点按；`overflow` 默认 visible，不裁剪）；v1.85 那条带 `!important` 的 `body.fps-on #fps-badge` top 规则必须删掉，不然它会压过锚定规则；展开态与收起态胶囊是同一个元素同一位置，牌子自然也在同一位置；桌面端牌子仍不显示（媒体查询外无 `.show` 规则）。验证：两段内联 JS 均过 `node --check`；CSS 大括号平衡；静态核对——锚定规则在位、v1.85 的 58px 规则已删、牌子挂进胶囊的 JS 在位。局限：本机无真机、无 Android 构建环境，以泰英真机为准（开帧率，展开态与收起态各看一次，牌子是不是紧贴在胶囊正下方）。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏、APK 壳（MainActivity.kt、build.gradle 未动）。只改 GitHub，空间版不由青灵负责同步。版本号：网页-only 升 v1.88（webVersion 1.88；apkVersionName 仍 1.87、apkVersionCode 仍 20，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.87 — 2026-12-11

- **慢速滑动顶栏不收起修好 + 更新日志滑动区下角改圆润（青灵，2026-12-11 改；泰英 2026-12-11 反馈“手指滑得特别慢顶栏就不收起，一直特别慢就一直不收起；点了收起无论怎么滑、往下拉也不展开，只有点了展开才展开；点了展开往上滑还是要收起”，随后追加“更新日志那个问题也修复好，就是装 APK 那个”）。** ①滚动收起/展开改按累计滑动距离触发，不看速度：根因（代码实锤，index.html 滚动监听）：旧逻辑要求“单帧位移 > 8px”（`currentY > lastScrollY + 8`）才收起/展开，而 `lastScrollY` 每帧都更新；手指滑得特别慢时每帧只动 1-2px，条件永远不成立，累计的距离每帧都被丢掉，所以一直不收起。修法：新增 `scrollAccumDown / scrollAccumUp` 累计，往下累计 24px 收起（且须滚过 80px），往上累计 24px 展开，回顶部 40px 内也展开；方向一变就把反方向的累计清零，慢速小步滑动的累计不再每帧重置；程序滚动（点“下一题”滚回）期间不攒“上滑展开”，免得滚完立刻弹出来。②手动点按锁定（保持之前一致）：点了收起（`headerCollapsed` 为真）滚动监听整段跳过，无论怎么滑、往下拉也不展开，只有点了展开（`setHeaderCollapsed(false)`）才解除锁定；点了展开后 `headerCollapsed` 为假，往上滑的自动收起照常恢复。③更新日志滑动区下角改圆润（壳侧改动，随本版 APK 发；补丁来自 v1.85 备好的 `changelog-corner-fix-v186.patch.md`）：根因是 `MainActivity.kt` 的 `showChangelog` 里滑动区是一个裸 `ScrollView`，没有背景也不裁剪子 View，列表比视口长时底部可视边缘是被截断的卡片直边（矩形），只有顶部首张卡片的 18dp 圆角看得见；弹窗本身的玻璃底四角本就是 28dp 全圆、每张版本卡片也是 18dp 全圆，问题只在滑动区视口没有圆角裁剪。修法：给滑动区一个 18dp 圆角 outline 并开 `clipToOutline`（补两个 import：`android.graphics.Outline`、`android.view.ViewOutlineProvider`），滚动内容在视口上下两端都被裁成圆角，只裁剪、不加背景、不改卡片、不改懒加载；其余弹窗（检查更新/关于）共用 `showGlassDialog`，不受影响。验证：两段内联 JS 均过 `node --check`；CSS 大括号平衡；静态核对——累计变量与 24px 阈值在位、手动锁定分支在位、`outlineProvider/clipToOutline` 在位、两个 import 在位。局限：本机无真机、无 Android 构建环境，以泰英真机为准（特别慢速上下滑、点收起后下滑、点展开后上滑各试一次；装 1.87 APK 后点更新日志，滑动到列表中间与底部看滑动区上下四角是否都是圆角）。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏。只改 GitHub，空间版不由青灵负责同步。版本号：网页与 APK 同升 v1.87（versionCode 20，webVersion 1.87、apkVersionName 1.87，apkDownloadUrl 指向 apk-v1.87 直链）；本次是泰英明确要求更新 APK 包体（更新日志下角圆润是壳侧改动），按规矩算大更新，要装新 APK 才生效壳侧修复与新包体，网页热更新只生效滚动距离修复与版本号。

## v1.86 — 2026-12-11

- **顶栏/胶囊的实时模糊换静态磨砂（青灵，2026-12-11 改；泰英 2026-12-11 建议“顶栏的磨砂玻璃如果是实时渲染、功耗大、不利于维持帧率，就换成没有实时渲染的磨砂玻璃效果，视觉差不多、帧率稳到 120 帧”）。** 核实结论：实时 `backdrop-filter: blur(12px) saturate(1.35)` 只在两处——手机端顶栏 `#main-header` 与收起/展开胶囊 `#expand-header-fab`；电脑端顶栏是实色 `bg-white`，本来就没有实时模糊。顶栏是 sticky 全宽条，滚动时每帧都要重算下面 813 张卡的模糊，是帧率/功耗的拖累点（此前 v1.68 滚动降模糊、v1.76 形变期关模糊都只能缓解，不能根除）。修法：去掉两处 `backdrop-filter`，底色不透明度提到 0.96–0.98（下面内容几乎不透上来），再叠一层只光栅化一次的内联 SVG 噪点纹理（`:root` 的 `--frost-noise`，120px 平铺、7% 不透明度灰色颗粒）模拟磨砂感；颜色、描边、阴影、顶部高光与原来一致，不改布局、不改功能。顺带换掉三处只在打开时才算的 Tailwind 实时模糊：批量操作浮条 `backdrop-blur-md`（底色已是 `bg-slate-900/95`，去掉无感）、单词弹窗与备份弹窗遮罩 `backdrop-blur-sm`（遮罩不透明度 60%→70% 补一点遮挡感）。功能性模糊一律保留（遮中文盲测、测验选项遮罩、测验预开始封面是故意遮内容的，不是玻璃）。验证：两段内联 JS 均过 `node --check`；CSS 大括号平衡；静态核对——全文无 `backdrop-filter`/`backdrop-blur` 残留，顶栏/胶囊渐变不透明度 0.96–0.98、噪点变量在位。局限：本机无真机、无 Android 构建环境，帧率是否稳 120 以泰英真机开帧率牌在双列顶部上下快滑、点按展开收起为准。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏（本来就是实色，无改动）、APK 壳（MainActivity.kt、build.gradle 未动；v1.85 留下的更新日志下角圆润壳侧补丁不混进本版，随下个 APK 版本走）。只改 GitHub，空间版不由青灵负责同步。版本号：网页-only 升 v1.86（webVersion 1.86；apkVersionName 仍 1.84、apkVersionCode 仍 19，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.85 — 2026-12-11

- **帧率牌移到收起/展开胶囊正下方、挨着它（青灵，2026-12-11 改；泰英 2026-12-11 反馈“帧率开了之后显示帧率的那个 UI 做到收起展开那个胶囊的下方、挨着它一点点；更新日志里滑动更新日志的左右上角是圆润的、左右下角是矩形的，把下角也改成圆润的”）。** ①帧率牌（网页改动，本版已发）：根因是 `body.fps-on #fps-badge` 的顶是 64px，而胶囊顶 12px + min-height 40px、下沿 52px，帧率牌离胶囊 12px，不够贴；修法：帧率牌顶 64px→58px，距胶囊下沿 6px，紧贴在胶囊正下方，right 仍是 12px 与胶囊右对齐，同一条 `env(safe-area-inset-top)`，刘海区下两者相对位置不变；展开态与收起态胶囊都在同一位置，帧率牌不用再分两种位置。②更新日志滑动区下角改圆润（壳侧改动，不在本版网页里——更新日志弹窗完全是壳里原生的，`MainActivity.kt` 的 `showChangelog` → `showGlassDialog`，网页里没有任何更新日志 UI）：根因是滑动区是一个裸 `ScrollView`，没有背景也不裁剪子 View，列表比视口长时底部可视边缘是被截断的卡片直边（矩形），只有顶部首张卡片的 18dp 圆角看得见；弹窗本身的玻璃底四角本就是 28dp 全圆、每张版本卡片也是 18dp 全圆，问题只在滑动区视口没有圆角裁剪；修法已备好（`~/workspace/projects/zsb700/v185/changelog-corner-fix-v186.patch.md`）：给滑动区一个 18dp 圆角 outline 并开 `clipToOutline`，滚动内容在视口上下两端都被裁成圆角，只裁剪、不加背景、不改卡片、不改懒加载；随下个 APK 版本（v1.86）发布才生效——v1.84 的 APK 发布正在进行，此时把壳改动推上 main 会混进正在发布的 1.84 包体，且 version.json 的 apkVersion 仍是 1.84，与壳代码对不上，所以壳侧补丁不进本版。验证：两段内联 JS 均过 `node --check`；CSS 大括号平衡；静态核对——帧率牌顶 58px、与胶囊右对齐、同一条安全区。局限：本机无真机、无 Android 构建环境，帧率牌位置与更新日志下角圆角以泰英真机为准（开帧率看牌子是不是紧贴在胶囊正下方；更新日志下角圆角要等装了 v1.86 APK 后再验）。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏、APK 壳（MainActivity.kt、build.gradle 未动）。只改 GitHub，空间版不由青灵负责同步。版本号：网页-only 升 v1.85（webVersion 1.85；apkVersionName 仍 1.84、apkVersionCode 仍 19，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.84 — 2026-12-11

- **修更新弹窗里“网页内容”重复显示两行 + APK 包体同步更新到 v1.84（青灵，2026-12-11 改；泰英 2026-12-11 真机截图反馈“更新弹窗里网页内容为什么要显示两行？如果是错误就修一下；把 APK 包体也更新一下”）。** 根因（代码实锤，MainActivity.kt `checkForUpdates` 里约 923–932 行）：弹窗里“网页内容”那行 `statusRow(...)` 被复制粘贴写了两遍，两处文案一字不差（有新版时是“v旧 → v新（有新版，热更新不用重装）”，已是最新时是“v旧（已是最新）”），所以弹窗永远多出一行一模一样的网页内容行，截图里就是两行“🌐 网页内容：v1.82（已是最新）”；APK 包体那行只写了一遍，所以没重复。修法（只改壳里这一处，网页 index.html 不动）：删掉重复的第二遍 `statusRow` 调用，弹窗只剩网页内容一行 + APK 包体一行，共两行；APK 行的 8dp 间距照留。验证：Kotlin 源码里“网页内容：”字面只剩一处（有新版/已是最新两个分支在同一行三元里），`statusRow` 调用共两处（网页一行、APK 一行）；两段内联 JS 均过 `node --check`（网页未改，仅复核）；CSS 大括号平衡。局限：本机无真机、无 Android 构建环境，弹窗行数以泰英真机为准（点检查更新，看“已是最新版”弹窗是不是网页一行 + APK 一行）；APK 包体更新待主会话触发 Actions 发布 Release 后才有效。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏、网页内容。只改 GitHub，空间版不由青灵负责同步。版本号：网页与 APK 同升 v1.84（versionCode 19，webVersion 1.84、apkVersionName 1.84，apkDownloadUrl 指向 apk-v1.84 直链）；本次是泰英明确要求更新 APK 包体，按规矩算大更新，要装新 APK 才生效弹窗修复与新包体，网页热更新只生效版本号。

## v1.83 — 2026-12-11

- **顶栏整体上移、留白收紧 + 收起/展开改成同一个常驻胶囊（青灵，2026-12-11 改；泰英 2026-12-11 真机截图反馈“顶栏整体上移一些，空间利用合理一些；收起和展开两个胶囊要做成完全一样的，收起的明显比展开的小了些，相当于同一个胶囊放在那儿，点了收起点了展开就做相应的工作”）。** 截图逐项根因（都是代码实锤，不是猜测）：①收起的小、展开的大——之前是两个按钮：标题行里的栏内收起按钮（Tailwind `text-xs px-3 py-2`，约 30px 高、圆角 12px）和右上角的 `#expand-header-fab`（min-height 40px、padding 8px 16px、字号 13px、圆角 999px），尺寸、圆角、位置全不一样，收起的看着就比展开的小一圈；②顶部留白大——标题容器顶部内边距是 `calc(10px + env(safe-area-inset-top))`，容器本身还有 `py-3`（上下各 12px），标题行与工具行间距 10px、标题上边距 6px、进度条上下边距各 10px，层层叠加顶栏就高出一大截。修法（只改手机端顶栏，电脑端不动）：①删掉栏内收起按钮，只留 `#expand-header-fab` 一个胶囊，手机端常驻右上角（`visibility: visible; opacity: 1; pointer-events: auto`，桌面端保持原样、仍是收起时才显示），收起态和展开态是同一个元素、同一尺寸、同一位置（fixed top:12px+安全区 right:12px）、同一玻璃样式，只换文案“收起顶栏 ▲ / 展开菜单 ▼”和箭头方向（`updateFabLabel()` 只同步这一处）；徽章行右侧留 126px，不跑到常驻胶囊下面去；②顶栏整体上移、留白收紧：标题容器顶部内边距 10px→2px、底部 12px→8px，标题行与工具行间距 10px→8px，标题上边距 6px→4px，徽章行间距 6px→4px，进度条上下边距 10px→8px；安全区 `env(safe-area-inset-top)` 照留，刘海区不被盖；③FPS 牌开着时帧率牌一律移到胶囊下方（改走 `body.fps-on` 的 CSS 规则——之前只在收起时移，那时展开态胶囊是藏着的；现在胶囊常驻，展开态也得避让，`fps-below-strip` 的切换随之删掉）。验证：两段内联 JS 均过 `node --check`；CSS 大括号平衡；静态核对——栏内收起按钮 HTML 已删、CSS/JS 无残留引用（只剩 v1.83 注释里写明的根因说明）、胶囊只有一个（`expand-header-fab` 一处）、`fps-below-strip` 为零、顶部内边距已收紧。局限：本机无真机、无 Android 构建环境，顶栏上移幅度与胶囊是否完全一样大以泰英真机截图为准（顶部、滑下去收起、点胶囊展开各看一次）。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏、APK 壳（MainActivity.kt、build.gradle 未动）。只改 GitHub，空间版不由青灵负责同步。版本号：网页-only 升 v1.83（webVersion 1.83；apkVersionName 仍 1.78、apkVersionCode 仍 18，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.82 — 2026-12-11

- **美音/英音切换改成长胶囊 + 滑动小胶囊（青灵，2026-12-11 改；泰英 2026-12-11 反馈“美音英音切换做成和旁边按钮一样的玻璃 UI”，随后多次澄清最终口径：长胶囊、里面小胶囊横过去横过来，说的是美音/英音切换）。** ①外框：长胶囊，玻璃同款——电脑端 `rgba(255,255,255,0.15)` 白底半透明 + `rgba(255,255,255,0.25)` 白描边 + 圆角 999px，和旁边“备份/导入”等单个按钮同一套玻璃底色/描边/圆角（旁边按钮是 `bg-white/15 + border-white/25 + rounded-xl`，本框只是更圆）；手机端玻璃上外框与旁边按钮同款浅蓝玻璃（`rgba(219,234,254,0.94)` + 白描边），深色同理（`rgba(30,64,140,0.8)` + 蓝描边）。②小胶囊：外框内一个绝对定位指示块（`.accent-thumb`，`top: 3px; left: 3px; height: calc(100% - 6px); width: calc(50% - 3px)`），实底高亮——电脑端白底、手机端玻璃上深蓝 `#1e40af` 实底、深色 `#2563eb`，轻阴影 `0 1px 4px`；点美音时 `translateX(0)` 滑到左边盖住美音那格，点英音时 `translateX(100%)` 滑到右边盖住英音那格，滑动过渡 0.25s 弹簧缓动 `cubic-bezier(.32,1.08,.36,1)`（与 v1.81 顶栏曲线同一条），只动 transform；`updateAccentUI()` 只切换按钮的 `accent-on` 类（选中那格文字变色：电脑端深蓝字、手机端玻璃上白字）与外框的 `accent-uk` 类（小胶囊滑左/滑右），不再整串重写 className，初始化时也同步一次。③两格等宽等高：两个按钮 `flex: 1 1 0` 各占一半、`min-width: 0`、同一内边距 `7px 13px`、文字居中，🇺🇸 美音 US 和 🇬🇧 英音 UK 只文字不同，格子尺寸完全一致；中间无分隔线（v1.80 的黑底 `rgba(0,0,0,0.22)` 胶囊底与琥珀底选中态已整段删掉，无残留）。④收起/展开按钮不做滑动胶囊，保持 v1.81 原样——同一个按钮、同一位置原地切换（标题行“收起顶栏 ▲”与右上角“展开菜单 ▼”同一逻辑 `toggleHeaderCollapsed()`）。验证：两段内联 JS 均过 `node --check`；CSS 大括号平衡；静态核对——外框/小胶囊/两格等宽/无分隔线/无黑底残留。局限：本机无真机、无 Android 构建环境，滑动小胶囊以泰英真机为准（点美音滑左边、点英音滑右边各试一次）。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏、收起/展开按钮、APK 壳（MainActivity.kt、build.gradle 未动）。只改 GitHub，空间版不由青灵负责同步。版本号：网页-only 升 v1.82（webVersion 1.82；apkVersionName 仍 1.78、apkVersionCode 仍 18，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.81 — 2026-12-11

- **顶栏收起/放下动画改顺滑（青灵，2026-12-11 改；泰英 2026-12-11 反馈“收起和放下的那个动画很生硬，要像电脑端一样顺滑”）。** 根因（代码实锤）：①电脑端原版与手机端共用同一条规则 `#main-header { transition: transform 0.3s cubic-bezier(0.4,0,0.2,1) }`——手机端顶栏约 330px 高，0.3s 走完全程显得又快又硬，电脑端顶栏矮、同样 0.3s 看着就顺；②展开胶囊是 `display: none <-> inline-flex` 瞬切，顶栏滑走的瞬间胶囊突然弹出，视觉上更生硬；③过渡里还带了 `box-shadow 0.3s ease`，阴影动画每帧重绘，WebView 上拖帧。修法（只改过渡曲线与时长，阈值 80/40/8px、rAF 节流、header-no-anim 瞬间到位逻辑一律不动）：①顶栏与 main 上移统一改成 0.42s 弹簧缓动 `cubic-bezier(.32,1.08,.36,1)`（起步快、落定带一点回弹感，只动 transform，不动模糊/缩放）；②胶囊改成 opacity+transform+visibility 过渡（淡入淡出 + 上浮 8px），与顶栏同一条曲线同步出现/消失，不再突然弹出；③过渡里删掉 box-shadow。验证：两段内联 JS 均过 `node --check`；CSS 大括号平衡；静态核对——顶栏/main/胶囊三处过渡均为同一条弹簧曲线、胶囊无 display 瞬切。局限：本机无真机、无 Android 构建环境，收起/放下是否顺滑以泰英真机为准（往下滚收起、往上滑放下、点胶囊展开各试一次）。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏、APK 壳（MainActivity.kt、build.gradle 未动）。只改 GitHub，空间版不由青灵负责同步。版本号：网页-only 升 v1.81（webVersion 1.81；apkVersionName 仍 1.78、apkVersionCode 仍 18，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.80 — 2026-12-11

- **滚动收起/放下效果回来 + 收起后只剩展开胶囊 + 美音/英音分段选择器 + 阴影收轻（青灵，2026-12-11 改；泰英 2026-12-11 反馈“还是要滚动的效果，收起放下的滚动效果；美音切换的 UI 不好看，要设计一下”，随后补充“收起以后就只留一个展开菜单的那个胶囊按钮，其他的就不要，因为要全屏”）。** ①滚动效果：往下滚过 80px 顶栏 0.3s 平滑上滑藏起（`#main-header` 的 `transition: transform 0.3s`，只动 transform，不做灵动岛那种 FLIP 形变、不缩放、不模糊重算），回顶部 40px 内或往上滑超 8px 平滑放下展开（滚动监听 rAF 节流 + try/finally 沿用 v1.75 的硬化，阈值 80/40/8px 不变）；v1.79 手机端把 `header-hidden` 覆盖成 `transform: none`（只留窄条）是滚动效果消失的原因，本版删掉这条覆盖；收起/展开按钮仍在同一位置原地切换（标题行“收起顶栏 ▲”与右上角“展开菜单 ▼”是同一个逻辑，`toggleHeaderCollapsed()` 按 `header-hidden` 类判断视觉状态，`updateFabLabel()` 同步文案）。②收起形态（泰英补充口径，取代 v1.79 的窄条）：v1.79 那条窄条（小标题“专升本700词”+展开按钮）整个删掉——收起后顶栏整体藏起，页面上只剩右上角一个“展开菜单 ▼”玻璃胶囊按钮（`#expand-header-fab`，平时 `display: none`，顶栏收起时 `#main-header.header-hidden + #expand-header-fab` 显示，点它展开回全屏顶栏），其他什么都不留，保证全屏视野；胶囊从 header 里面移到 `</header>` 外面紧跟其后——transform 会困住 fixed 定位，放在 header 里会被一起滑走；手动收起时 `applyHeaderCollapsedLayout` 照电脑端一样把 main 上移贴顶（v1.79 只在电脑端上移、手机端留窄条高度的逻辑随窄条一起删掉），滚动自动隐藏时不这样做（v1.37 原意）；FPS 牌开着且顶栏收起时，帧率牌移到胶囊下方（`body.fps-below-strip`，`updateFabLabel`/`setFps` 里同步），不盖住展开按钮。③美音/英音分段选择器：原来是黑底方框（`bg-black/25`）里两个按钮，选中项琥珀底、未选中项蓝字，在玻璃顶栏上又黑又重、阴影糊字；改成 `.accent-seg` 分段选择器——同一条胶囊底（圆角 999px、内边距 3px），选中项实底高亮（电脑端深蓝底上白底 + 深蓝字、手机端玻璃上深蓝实底 + 白字，`box-shadow: 0 1px 4px` 轻阴影），未选中项透明，切换只换底色/字色（0.18s 淡入，无滑动条、无大阴影）；`updateAccentUI()` 只切换 `accent-on` 类，不再整串重写 className（避免与分段样式脱节）；顶栏工具按钮的通用玻璃底色规则加 `:not(.accent-btn)`，不再盖住选择器。④阴影整体收轻：顶栏阴影由 `0 3px 0` 改成 `0 1px 8px rgba(15,23,42,0.10)` 柔和单层小阴影（深色同理收轻），帧率牌与展开胶囊阴影由 `0 8px 22px` 改成 `0 4px 12px rgba(37,99,235,0.14)`。验证：两段内联 JS 均过 `node --check`（`new Function` 解析通过）；CSS 大括号平衡；静态核对——`header-collapsed-strip` 全文为零（窄条 HTML 与 CSS 全删）、展开胶囊在 `</header>` 外紧跟、收起时只剩胶囊（`header-hidden + #expand-header-fab` 选择器）、分段选择器类齐全（`.accent-seg` / `.accent-btn` / `.accent-on`）、`updateAccentUI` 只切类。局限：本机无真机、无 Android 构建环境，滚动收起/放下、胶囊、切换器以泰英真机为准（往下滚收起、往上滑放下、点胶囊展开、切美音/英音各试一次）。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏、APK 壳（MainActivity.kt、build.gradle 未动）。只改 GitHub，空间版不由青灵负责同步。版本号：网页-only 升 v1.80（webVersion 1.80；apkVersionName 仍 1.78、apkVersionCode 仍 18，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.79 — 2026-12-11

- **顶栏排版修：收起/展开按钮融进顶栏里面、徽章留安全区、工具按钮对齐（青灵，2026-12-11 改；泰英 2026-12-11 真机截图反馈“UI 有点不好看，收起那个按钮应该融入在顶栏里面，不要和字体那些重叠了”）。** 截图逐项根因（都是代码实锤，不是猜测）：①“收起顶栏 ▲”胶囊是 `position: fixed; top: calc(12px + env(safe-area-inset-top))` 的悬浮按钮——它根本不在顶栏文档流里，标题两行、徽章行从它下面经过就被盖住，浏览器里安全区还是 0、它就贴在 y=12px 处正好压在标题第二行上；②顶栏顶部没有任何安全区留白，徽章行贴着屏幕最顶，浏览器里系统状态栏（时间/电量/信号）直接盖在两枚徽章上面；③帧率/震动两个按钮的 `.fps-btn` 类只有 `display`、没有任何内边距/底色/边框/圆角样式，别的工具按钮都有 Tailwind 的 px/py 撑着，唯独它俩是裸文字，看着就是挤在一起的两块白底。修法（只改手机端 `@media (max-width:1023.98px)` 里的顶栏规则 + 收起相关 JS，电脑端不动）：①删掉悬浮胶囊，收起/展开改成同一个逻辑、两个栏内按钮——标题行里的“收起顶栏”按钮恢复在文档流里（标题右侧同一行，`.btn-collapse-mobile` 不再 `display: none`），收起后顶栏不整体滑走、只留一条窄条 `#header-collapsed-strip`（小标题“专升本700词”+“展开菜单 ▼”按钮同一条窄条内），窄条是顶栏自身的一部分（sticky 顶住顶部），不浮在页面内容上；手机端 `#main-header.header-hidden` 改成 `transform: none`、只隐藏标题块与分类导航、显示窄条，`setHeaderCollapsed`/滚动监听不再给胶囊摘 `hidden`（窄条显隐由 `header-hidden` 类走 CSS），两个按钮的文案由 `updateFabLabel()` 按 `.fab-label` / `.fab-arrow` class 一起同步；`applyHeaderCollapsedLayout` 只在电脑端才把 main 上移（手机端顶栏还在文档流里占着窄条高度，不用上移）；②顶栏顶部留安全区——标题容器 `padding-top: calc(10px + env(safe-area-inset-top))`，徽章行加行距、发音徽章整枚换行不截字，标题块 `flex-1 min-w-0`、标题不断词，标题两行完整显示不被盖；③帧率/震动按钮补上与其他工具按钮同一套胶囊样式（内边距 8px 14px、圆角 12px、12px 加粗字）；④FPS 牌开着且顶栏收起时，帧率牌移到窄条下方（`body.fps-below-strip`，`updateFabLabel`/`setFps` 里同步），不盖住展开按钮。注意：截图里“检查更新/更新日志/关于”三个按钮是壳注入的（MainActivity.kt `appUiJs`，样式跟“备份/导入”按钮走），网页里本来就没有，本版不动壳、不动注入逻辑；截图是 v1.78 APK 发布前的浏览器画面（状态栏还看得见），v1.78 APK 的真全屏由另路发布，网页热更新只生效顶栏排版。验证：两段内联 JS 均过 `node --check`；CSS 大括号平衡（135/135）；静态核对——悬浮胶囊已删（全文无 `fixed top-3 right-3` 的胶囊）、窄条在 `</header>` 内、两个按钮都在栏内且 `onclick` 都是 `toggleHeaderCollapsed()`、ID 引用齐全（main-header / expand-header-fab / fab-label / fab-arrow / header-collapsed-strip）、`fabEl` 残留引用为零。局限：本机无真机、无 Android 构建环境，顶栏排版以泰英真机截图为准（顶部、滑下去收起、点窄条展开各看一次）。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏、APK 壳（MainActivity.kt、build.gradle 未动）。只改 GitHub，空间版不由青灵负责同步。版本号：网页-only 升 v1.79（webVersion 1.79；apkVersionName 仍 1.78、apkVersionCode 仍 18，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.78 — 2026-12-11

- **顶栏：灵动岛之前原版布局 + 玻璃质感，灵动岛动态效果彻底去掉（青灵，2026-12-11 改；泰英最后定调“玻璃的质感、UI 设计可以保存，但主要还是以最开始那个版本为主”——顶栏以原版布局结构为主，质感保留玻璃，不是回到完全朴素的原版，也不是留岛版的布局）。** 对照原版提交 f354111（v1.61，bb58de7 v1.62 做岛之前）：原版顶栏是全屏静态条，标题/工具/进度/分类按原版位置摆（分类是通栏页签 flex-1 + 下边框指示，标题 16px、按钮/进度原版尺寸）。修法（只改手机端 `@media (max-width:1023.98px)` 里的顶栏规则）：删掉岛版布局——椭圆胶囊分类、标题缩小/弱化、按钮缩小成浅蓝小胶囊、进度去分隔线改尺寸、内边距收紧、文字描影；保留玻璃质感——浅蓝渐变 + blur(12px) saturate(1.35) + 描边/阴影/顶部高光（深色同步）；只留为玻璃可读性必需的颜色适配（浅色玻璃上深字、深色玻璃上浅字），不改位置尺寸。岛残留复核：全文 `island` 字面只剩一处——FPS 开关旧 localStorage 键 `zsb700_island_fps` 的一次性迁移读取（功能性保留）；`island-shell / island-mini / island-morphing / island-fold / islandSetMini / islandInit / islandMode / --island-space` 与 WAAPI `animate(` 形变调用全部为零（v1.77 已删干净，本版复核确认）。保留的功能（一个不少）：顶栏菜单里的检查更新、更新日志、关于、深色三档切换、备份/导入、美音/英音切换、震动开关（按钮点按震一下，中央处理器统一 16ms 单次）、FPS 牌、发音徽章（🟢 有道 / 🔵 百度 / 🟡 离线）、分类 1–5、双列默认+记忆、语音预载、更新/下载逻辑；电脑端不动（本来就是原版）。注意：本次推送前 a7b9cf6 曾按上一版口径把顶栏恢复成完全朴素版，本版以“原版布局 + 玻璃质感”纠正 index.html，版本号不变。

- **修“展开菜单点不到”（青灵，2026-12-11 改；泰英报“手机上点展开、点开菜单，现在点不到了”）。** 根因（代码位置）：①App 的 WebView 是 edge-to-edge，系统状态栏（时间/电量）盖在页面最顶约 24–54 CSS px 上、会吃掉那里的点按，而 viewport meta 没有 `viewport-fit=cover`，`env(safe-area-inset-top)` 在 App 里恒为 0，页面根本不知道状态栏在哪；标题行里的手机版“收起顶栏”按钮正在 y≈10–40px，上半截在状态栏底下，点按落到系统上；②展开胶囊唯一的保护是壳的 JS 注入（top 再加状态栏高），浏览器里没有、注入失败就失效，而且胶囊只有 32px 高、贴在屏幕最顶边；③展开/收起是两个按钮两个地方（标题行里的收起、右上角的展开），`headerCollapsed` 状态只记手动收起——滚动自动隐藏时它仍是 false，状态与视觉不一致。修法：viewport 加 `viewport-fit=cover`；胶囊改成同一个按钮常驻右上角原地切换（`toggleHeaderCollapsed()` 按 `header-hidden` 类判断视觉状态，`updateFabLabel()` 在收起/展开/滚动三处同步文案“收起顶栏 ▲ / 展开菜单 ▼”，初次加载也同步一次），标题行里的手机版收起按钮不再单独留（`.btn-collapse-mobile`，电脑版按钮不动）；胶囊与顶栏同款玻璃（浅蓝渐变 + 模糊 + 描边 + 阴影，深色同步），顶缘 `calc(12px + env(safe-area-inset-top))` 避开刘海/安全区，44px 高可点区域；FPS 牌开着时胶囊下移一档（`body.fps-on`，`setFps` 里挂），不与帧率牌重叠。验证：两段内联 JS 过 `node --check`；CSS 大括号平衡；静态核对胶囊常驻显示、文案切换、标题行按钮隐藏。本机无真机，手机上点得到、点得准以泰英真机为准（点胶囊收起、再点同一位置展开，分别在顶部与滑下去后各试一次）。

- **App 真全屏：状态栏/导航栏藏起，时间电量不再显示（青灵，2026-12-11 改；泰英追加“App 全屏时手机上不要再显示时间和电量信息，做成真正的全屏”；壳改动已在 a7b9cf6，本版网页侧配合）。** 根因：壳之前只是 edge-to-edge + 透明栏，系统图标仍画在网页顶栏上方。修法（MainActivity.kt，a7b9cf6 已推）：onCreate 里 `WindowInsetsControllerCompat.hide(Type.systemBars())` + `BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE`（边缘上滑临时唤出、松手自动再藏），`onWindowFocusChanged` 拿到焦点再藏一次（弹窗/切后台回来系统栏可能重现）；刘海短边模式主题里早有（themes.xml `windowLayoutInDisplayCutoutMode=shortEdges`，不用另加），网页顶栏蓝底从屏幕最顶铺下来、顶住刘海区；注入网页的状态栏/导航栏高度改按 0（再按旧高度留内边距，顶栏上方会多一截蓝底空条、底部多一截空白），兜底菜单下边距也不再加导航栏高度，四个量高度的旧函数（statusBarHeight / navigationBarHeight / statusBarHeightDp / navigationBarHeightDp）随之删掉，`__zsb700IslandMeasure` 残留回调也一并删掉。本次是原生壳改动，按泰英规矩算大更新：APK 与网页同升 v1.78（versionCode 18），要装新 APK 才生效全屏，网页热更新只生效顶栏与胶囊。验证：本机无真机、无 Android 构建环境，全屏与顶栏以泰英真机为准（装 1.78 APK 后看时间电量是否消失、顶栏是否顶住顶部无空条）。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）。只改 GitHub，空间版不由青灵负责同步。版本号：网页与 APK 同升 v1.78（versionCode 18，webVersion 1.78）。注意：本次只推 main，不触发 Actions 发布，version.json 已写 1.78 而最新 Release 仍是 1.75，APK 包体更新待 Release 后才有效；网页热更新不受影响。

## v1.77 — 2026-12-11

- **去掉灵动岛，手机端同步电脑版静态顶栏（青灵，2026-12-11 改；泰英 2026-12-11 定调“算了，不能原知道这些了，还不如就同步成电脑版的那种模式，不要再搞灵动岛这些了”，并三次澄清：顶栏要全屏顶住顶部，滚动时收成右上角胶囊，就是最开始没做灵动岛那个版本、跟电脑端一模一样）。** 电脑端原版对照（v1.76 快照行号）：顶栏本体 `#main-header`（行 550）`sticky top-0` 全宽，标题、发音徽章、工具按钮、进度、分类 1–5 直接摆出来；收起动画（行 136–150）`.header-hidden { transform: translateY(-100%) }` 过渡 0.3s；右上角“展开菜单 ▼”胶囊 `#expand-header-fab`（行 506–509）平时 `hidden`、只在顶栏藏起时显示；滚动触发（行 2897–2955，rAF 节流 + try/finally）：往下滚过 80px 藏顶栏、显示胶囊，回顶部 40px 内或往上滑超 8px 显示顶栏、隐藏胶囊；`setHeaderCollapsed`（行 3331–3360）收起加 `header-hidden` + 显示胶囊、展开反之，再调 `applyHeaderCollapsedLayout`（收起时 main 上移一个顶栏高度贴顶）；收起按钮原版两个（行 565 `lg:hidden`、行 594 `hidden lg:flex`）。修法：①删掉手机端岛式覆盖（`fixed / top: 10px+安全区 / left: 50% / width: calc(100%-20px) / border-radius: 30px`），改回与电脑端同一条规则 `position: sticky; top: 0; left: 0; width: 100%; transform: none; border-radius: 0`——全屏顶栏顶住顶部，左右顶到屏幕边缘，滚动时顶在顶部不动；玻璃材质从删掉的空壳层移回顶栏自身（浅蓝玻璃渐变 + blur(12px) saturate(1.35) + 描边/阴影/顶部高光，深色同步）；②删掉手机端对 `#expand-header-fab` 的 `display: none !important` 与对 `.header-hidden` 的 `translate3d(-50%,0,0)` 抵消，手机端无条件走电脑端滚动分支（80/40/8px 阈值不变），胶囊出现/消失只是 `hidden` 类切换，无 FLIP、无缩放；③恢复被岛 CSS 藏掉的两个“收起顶栏”按钮；④删干净岛代码：CSS 约 218–492 行（`.island-shell` 及其 `::before`、`.island-mini` 药丸 198px/54px 与 `h1::before/::after` 发音 emoji、`.island-fold`、`.island-morphing`、`.island-prep`、`.island-scrolling`、`.island-animating`、`--island-space` 与 `body > main` 留白）、HTML 行 643 `<div class="island-shell">`、JS 约 2880–3360 行（`islandSetMini` FLIP WAAPI、`islandSetSpace`、`islandMeasure`/`islandMiniSpace`/`islandTopOffset`、`islandInit`（含点按展开/收起、点空白收起）、`islandMode` 三态机、`islandAutoApply`/`islandAutoSwitchReady`、`islandManualClose`、`islandMq` 切换监听、`setAudioRoute`/`currentAudioRoute`/`AUDIO_ROUTE_LABELS`、滚动监听岛分支、`setHeaderCollapsed` 岛分支、`applyHeaderCollapsedLayout` 岛分支、`switchTab` 的 `keepIslandOpen` 块、分批建卡的岛守卫），全文 `island` 字面只剩一处——FPS 开关旧 localStorage 键 `zsb700_island_fps` 的一次性迁移读取；两处底部胶囊注释的“灵动岛样式”措辞也已改掉；⑤发音状态只留展开徽章 `#engine-status-pill` 一个（🟢 有道 / 🔵 百度 / 🟡 离线），药丸状态随岛一起删；⑥FPS 牌功能保留、改名去岛化（`toggleFps`/`setFps`/`fpsBadge`/`fpsTick`，按钮 `btn-fps`、徽章 `fps-badge`、键 `zsb700_fps`，旧键迁移读一次）；搜索框不动（它在闪卡模块内，不在顶栏）。后果写清：点分类 2（26 天打卡计划）不再有“保持展开”特殊处理——切到曾滑过的位置后按电脑端滚动逻辑正常走（往下过 80px 藏顶栏、往上滑或回顶部显示），v1.67 那条“点分类 2 不自动收岛”随岛失效，不再单独保留。验证：两段内联 JS 均过 `node --check`；CSS 大括号平衡；手机端顶栏 sticky/top 0/宽 100%/圆角 0、胶囊不再隐藏、两个收起按钮恢复，均已静态核对。局限：本机无真机、无 Android 构建环境，滚动收起/胶囊/帧率以泰英真机为准。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏（本来就是这个模式）、APK 壳（MainActivity.kt、build.gradle 未动）。只改 GitHub，空间版不由青灵负责同步。版本号：网页-only 升 v1.77（webVersion 1.77；apkVersionName 仍 1.75、apkVersionCode 仍 17，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.76 — 2026-12-11

- **岛动画掉到十几帧修：留白过渡取消、形变只动 transform、滚动第一帧就关岛模糊、滚动/形变期暂停分批建卡（青灵，2026-12-11 改；泰英 2026-12-11 真机实测“动画做得不好，一动起来就掉到十多帧”，并定下新规矩：一般更新只热更新网页、不上传新 APK，只有大更新才打新 APK——本次网页-only，webVersion 升 1.76，apkVersionName/apkVersionCode 不动、不打 APK）。** 根因（对照小说岛逐项核对过，不是猜测）：①`body > main` 的 `padding-top` 有 0.40s 过渡，过渡期间每帧都要重排整个 813 张卡的网格；islandMeasure 在页面加载、+350/+1200ms、每次展开落定、ResizeObserver 回调里都会调 islandSetSpace，等于每次展开后都有一段 400ms 的全页布局动画，手机 WebView 上这就是掉到十几帧的窗口——v1.72 的 `body.island-animating` 只在形变 400ms 内关过渡，落定后 islandMeasure 那一下照样走过渡；②形变 WAAPI 关键帧里带了 `borderRadius`，Chromium 里圆角动画不是合成器动画，每帧都要重绘整岛；小说岛 createIsland 的 FLIP 只动 transform（`head.animate([{transform: from}, {transform: to}])`），圆角随类瞬切；③滚动中岛模糊降级只在 rAF 回调里加 `island-scrolling`，手指动起来到 rAF 跑之间那几帧还在算 blur(12px)；④帧率牌本身是常驻固定层还带 blur(10px)，是页面上第二块实时模糊；⑤双列分批建卡一帧 12 张，在滚动帧里也在建卡、登记观察器，抢滚动帧预算。修法：①留白过渡直接取消（`transition: none`），留白瞬切（小说岛 v2.1.8 也是占位瞬间落定），形变期视觉连续由 islandBodyAnim（main translateY，合成器动画，与小说岛同款）承担；②形变 WAAPI 只剩 transform，删掉 borderRadius 关键帧与 rFrom/rTo 两次 getComputedStyle；③滚动事件里同步加 island-scrolling（类切换很便宜），rAF 里原有 140ms 停稳摘除逻辑不动；④帧率牌改实底渐变、去掉 backdrop-filter；⑤分批建卡在滚动/形变期间暂停一帧（island-scrolling 或 island-morphing 时只排下一个 rAF、不建卡），停稳/落定后继续。content-visibility 复核：规则仍挂在 `#flash-cards-grid > div` 上（固有高 340px），离屏卡本来就不渲染，本版不动它；预加载观察器 v1.65 已修成只观察新卡，本版不动发音链/预加载。验证：两段内联 JS 待 node --check；本机无真机、无 Android 构建环境，帧率以泰英真机开帧率牌在双列顶部上下快滑、点按展开收起为准。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏、APK 壳（MainActivity.kt、build.gradle 未动）。只改 GitHub，空间版不由青灵负责同步。版本号：网页-only 升 v1.76（webVersion 1.76；apkVersionName 仍 1.75、apkVersionCode 仍 17，不打 APK、不触发 Actions 发布）；网页热更新推上 main 即生效。

## v1.75 — 2026-12-11

- **灵动岛三大故障一次修好：上下滑自动收起恢复、点按收起/展开恢复 400ms 形变动画、发音路径状态恢复跟随（青灵，2026-12-11 改；泰英 2026-12-11 真机录屏实测提出“上下滑岛也不收回去、点按收回去没有动画、展开动画又卡又顿，还不如之前做的版本，灵动岛的动态效果去哪里了”）。** 逐帧证据（v1.73 录屏 10.3 秒，1080×2400，1fps 抽帧）：岛展开态上下滑全程不收起、一直占着大半屏；1.16s 形变中间帧半透明、内容与页面透叠；5.82s、6.98s 岛突然瞬切、无动画。根因（全部是代码实锤，用 git diff 和 jsdom 冒烟复现确认过，不是猜测）——v1.73 重写岛代码时误删了三个声明，调用全留着：①`let lastIslandAutoSwitch = 0;` 被删（v1.72 有，v1.73 diff 第 126 行删掉），滚动监听第一次到阈值（>48px 收起 / <8px 展开）就抛 ReferenceError，rAF 回调在 `tickingScroll = false` 之前抛错，tickingScroll 永远卡在 true，之后所有滚动事件都被挡掉，滚动监听永久死亡——上下滑再也不收起；②`function islandSetSpace(px)` 被删（v1.72 有，v1.73 diff 第 127 行删掉），islandSetMini 在接近顶部（最常见情况）类已切完、WAAPI 形变动画还没建就抛错，岛瞬切、无动画；islandMeasure 在页面加载时也抛错，ResizeObserver 和重测量定时器全没挂上，展开留白停留在初始值；③`currentAudioRoute` / `setAudioRoute` / `AUDIO_ROUTE_LABELS` 被删（v1.73 diff 第 140、143 行），islandInit 在 DOMContentLoaded 时抛错，发音徽章更新（updateEngineBadge）每次切发音路径也抛错，药丸状态永远停在默认“🟢 有道”。修法：①把三个声明按 v1.72 原文补回（lastIslandAutoSwitch、islandSetSpace、currentAudioRoute + setAudioRoute + AUDIO_ROUTE_LABELS，位置在 islandToken 附近）；②滚动监听 rAF 回调包上 try/finally——以后里面再抛错，finally 也一定把 tickingScroll 放回 false，滚动监听再也不会被一次报错永久杀死；③islandInit 加幂等 guard（重复执行时直接返回），防止 click 处理器重复挂载导致一次点按触发两次切换（收起后立刻又展开，看着像“点按没有动画”）。形变本身不动：仍按小说岛做法（外壳 FLIP 真实尺寸比缩放，400ms cubic-bezier(.32,1.06,.36,1)，形变期内容 opacity 0 藏干净只留空壳，落定后目标内容 180ms 淡入，标题单层；对照 qingling231011/xiaoshuo 最新 main 的 createIsland.setState 逐项核对过：700 独有的是展开岛约 420px↔药丸 54、sy 约 7.8（小说岛约 3.5），形变期藏内容、壳切实底关模糊、不逐帧重排这几项 v1.73 已有，这次不动它）——这次坏的不是形变设计，是三个声明被删，补回就是修好，不再换路子。验证（jsdom 冒烟，移动端 390px 视口，WAAPI/ResizeObserver/IntersectionObserver 打桩，getBoundingClientRect 按真实尺寸 370×420↔198×54 打桩）：修前复现——滚到 200px 抛 `lastIslandAutoSwitch is not defined`、岛不收起，第二次滚动零报错（监听已死）；点按抛 `islandSetSpace is not defined`、WAAPI 调用 0 次；加载抛 `currentAudioRoute is not defined`。修后——加载零报错、--island-space 量出 442px；滚到 200px 自动收起（1 次形变，落定后 morphing 类摘掉、药丸在）；滚回 0px 自动展开（形变 keyframes scale(0.5351,0.1286)→scale(1,1)）；点标题收起（1 次形变，keyframes scale(1.8687,7.7778)→scale(1,1)，落定后药丸在）；点药丸展开（1 次形变，落定后展开态）；setAudioRoute('baidu'/'offline') 正常切换 data-audio-route，无效值忽略；两段内联 JS 均过 node --check。局限：本机无真机、无 Android 构建环境，帧率与体感以泰英真机开帧率牌为准；MainActivity.kt 未动、无需编译。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏。只改 GitHub，空间版不由青灵负责同步。版本号：网页与 APK 同升 v1.75（versionCode 17，webVersion 1.75）。注意：本次只推 main，不触发 Actions 发布，version.json 已写 1.75 而最新 Release 仍是 1.74，包体更新待 Release 后才有效；网页热更新不受影响。

## v1.74 — 2026-12-11

- **发音闪卡视图：第一次打开默认双列，之后记住上次的选择（青灵，2026-12-11 改；泰英 2026-12-11 追加“第一次打开默认进双列视图，之后记住上次的选择”）。** 根因：v1.54 只用 sessionStorage 记本次会话的选择，默认还写死单张——浏览器从后台清掉重开就回到单张。修法：默认改成双列（无记录时进双列）；选择存到 localStorage（键 zsb700_flash_view，与震动开关、帧率开关同一类本地偏好，不进学习存档，换设备不强制同步），退出时是双列下次还是双列、是单张下次还是单张；旧的 sessionStorage 值仍当迁移来源读一次（本地没记录时才看它），切换时双键都写；启动时胶囊亮显跟记住的视图一致（已有 updateFlashViewToggleUI 启动调用，不用另加）。电脑端和手机端同一份网页代码，同一套逻辑。未动范围同上。

- **APK 没发布就不显示更新：检查更新先探测安装包直链，包真实存在才显示有新版、才允许下载（青灵，2026-12-11 改；泰英 2026-12-11 提出“APK 没有上传好的话就不要让更新的时候显示说有新的版本的 APK，只有等 APK 真的打包上传好了才在版本更新里面显示出来”）。** 根因（实测确认）：v1.73 把 apkDownloadUrl 改成具体 tag 直链 https://github.com/erling060512-sudo/700/releases/download/apk-v1.73/ZSB700.apk 后，Release 没发出来时这个直链是 404——2026-12-11 实测主链和 gh-proxy 镜像都是 404；但 App 的检查更新只看 version.json 里的 apkVersionCode，比本地新就显示“有新版 APK”、给下载按钮，一点下载就失败。以前 latest/download 在 Release 没出来时还能下到旧版包（错但不报错），现在直链直接 404 报错，所以泰英每次都看到下载失败。修法（只改 MainActivity.kt 的检查/下载链路）：①检查更新时，在后台线程里先对 apkDownloadUrl 做一次 HEAD 探测（复用 v1.73 已有的 probeUrlMs，3 秒超时、跟随重定向，200–399 算存在，404/超时算不存在），主链不通再探 gh-proxy 镜像，两条都通不过就当包还没发布；②包还没发布时：APK 那一行显示“新版 APK 还没发布，稍后再试”，不给下载按钮，网页热更新照常给；网页也已是最新时，手动检查弹“新版 APK 还没发布”而不是误导的“已是最新版”；③未发布的 APK 版本号不进“以后再说”的 dismissKey，不然自动检查会把“包还没发布”当成用户点过以后再说而一直静默；④startApkUpdate 再加一道防线：选源探测主链和镜像都失败时，直接报“新版 APK 还没发布，请稍后再试”，不再把两个 404 源塞进 DownloadManager 走一遍、最后才报含糊的“下载失败”。网页热更新不受影响（raw index.html 推上 main 就有）。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏、灵动岛。只改 GitHub，空间版不由青灵负责同步。版本号：网页与 APK 同升 v1.74（versionCode 16，webVersion 1.74）。注意：本次只推 main，不触发 Actions 发布，version.json 已写 1.74 而最新 Release 是 1.73，包体更新待 v1.74 Release 后才有效；网页热更新不受影响。

# 更新日记

以后每次改动完，这里同步记一笔，版本号往上加。

## v1.73 — 2026-12-11

- **APK 下载慢修好：改走系统 DownloadManager + 主链/镜像测速选源，切后台照样下（青灵，2026-12-11 改；泰英 2026-12-11 提出“GitHub 上拉 APK 很慢，才 2.94MB 应该很快”，追加“国内国外都要支持、切后台下载不能失败”）。** 根因有二——①GitHub Releases 的 CDN 在国内常被限速/不稳，App 内旧下载是单线程 HttpURLConnection + 8KB 缓冲，先跳到 objects.githubusercontent.com 再下，小缓冲把限速放大；我这边测约 1.1MB/s、2.6 秒下完，但泰英在国内手机上明显慢。②旧下载跑在 App 自己的前台线程里，切后台/锁屏/系统回收时会断。修法（选了系统 DownloadManager，没选“HttpURLConnection 加大缓冲+前台服务保活”：系统服务自带断点续传、多连接优化、切后台照样下，比应用内自己保活更稳，通知也由系统管）：①startApkUpdate 改走 DownloadManager：App 内玻璃弹窗进度 + 系统通知双通道，进度按真实已下字节/总量算，不再卡住不动；②直链：version.json 的 apkDownloadUrl 改成具体 tag 的直链 https://github.com/erling060512-sudo/700/releases/download/apk-v1.73/ZSB700.apk，不再走 latest/download 多跳一次重定向；工作流加了校验步骤，version.json 直链与版本号对不上就拦住构建；③备用镜像：主链 GitHub 直链（国外快）+ gh-proxy.com 镜像备用（国内快，2026-12-11 实测：完整 2.94MB 包与直链字节一致；ghproxy.cn 同期只有 3.4KB/s、mirror.ghproxy.com 不通，不用这两家）；选源不硬编码地区——下载前对主链和镜像各做一次 3 秒 HEAD 连通性探测，取响应最快的那条当首选，探测都失败就按主链→镜像顺序试；下载中 15 秒没有新字节自动切另一条源，主备都失败才报下载失败，不静默失败；④切后台：下载由系统服务跑，切后台/锁屏/来电话都不中断，下载完成系统通知提醒，下载 id 与文件路径记在 SharedPreferences，App 被回收也没事，回 App 后 onResume 查状态、完成了自动调起安装，不用重新下；⑤最后兜底：个别机型阉割了系统下载器时走旧的 HttpURLConnection 直下（缓冲提到 64KB）。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏。只改 GitHub，空间版不由青灵负责同步。版本号：网页与 APK 同升 v1.73（versionCode 15，webVersion 1.73）。注意：本次只推 main，不触发 Actions 发布，version.json 已写 1.73 而最新 Release 仍是 1.72，包体更新待 Release 后才有效；网页热更新不受影响。

- **灵动岛形变恢复：对照小说阅读器做法搬过来，v1.72 瞬切不对（青灵，2026-12-11 改；泰英 2026-12-11 纠正“灵动岛的动态效果怎么直接没有了，还是要有动态效果，就是和小说阅读器那种一样”）。** 小说岛做法对照结果（读了 qingling231011/xiaoshuo 最新 main 的 createIsland.setState 与 v2.0.5/v2.0.7/v2.0.9 三块 CSS）：①外壳 FLIP 真实尺寸比缩放（展开约205高↔药丸54，sy约3.8），440ms cubic-bezier(.32,1.10,.36,1)，transform-origin 顶边中心、left:50% 锚定，dx/dy 钳制 60/90px；②形变期两套内容 opacity 0 隐藏、文字不参与拉伸，外壳不透明实底，落定后目标内容 160ms 淡入交接（v2.0.5）；③材质恒定不切换（v2.0.9：展开/收起/悬浮/形变/滚动中同一套玻璃、恒定 blur(16px)）；④will-change 只在形变期加、结束即撤；⑤内容层 translateY 与岛同 440ms 曲线同步，留白瞬间落定（v2.1.8），不逐帧重排。700 独有的问题（逐项修）：①展开岛约300px↔药丸54，sy约5.5，比小说岛 3.8 大——形变期内容必须藏干净（.island-morphing 下 .island-fold 与 h1 都 opacity 0），只留空壳形变；②700 曾有独立标题层飞过去，小说岛没有——双标题是重影来源之一，本版不恢复标题层，标题随目标内容淡入，全程单层；③700 曾在形变期切实底/切模糊来回换材质，本版形变期只在壳上切一次近不透明实底+关模糊（400ms 内），落定恢复玻璃，中途恒定；④700 曾有 opacity:0 !important 盖掉 WAAPI 淡入（v1.69 真根因），本版形变期隐藏只用 CSS 类管 opacity，WAAPI 只动 transform 与 border-radius，两者不打架；⑤700 留白 padding 过渡逐帧重排 813 张卡，本版留白瞬间落定+内容层 translateY 与岛同曲线同步（照搬小说岛 v2.1.8）。修法：islandSetMini 改回 FLIP——先记旧几何/旧圆角/内容层位置，再切 island-mini 类、记新几何，dx/dy 钳制 60/90、sx/sy 真实尺寸比，400ms cubic-bezier(.32,1.06,.36,1)（小说岛 440ms/1.10 略收一点），transform + border-radius（药丸 999px↔展开 30px）一起走 WAAPI，形变期加 .island-morphing（will-change、overflow:hidden、内容 opacity 0、壳实底关模糊），落定摘掉该类、目标内容 180ms 淡入交接；打断重开时 token 守卫清掉旧动画与残留类；减速运动偏好仍瞬切。保留：收起药丸居中、标题完整、分类胶囊、玻璃材质、深色跟随系统、FPS 牌、震动（点按展开/收起震、滑动自动收起不震）、点分类 2 不自动收岛、顶部滞回（展开 <8px、收起 >48px，自动切换冷却 200ms）。未动范围同上。

- **双列视图（发音闪卡双列）岛形变/滚动卡顿修（青灵，2026-12-11 改；泰英 2026-12-11 强调“特别是在双列视图里，灵动岛的动态效果太卡顿、太不好”）。** 根因：双列模式把 813 张卡全量进 DOM，岛 backdrop-filter 在滚动/形变时每帧重算下面所有卡的模糊，形变又同时发生，三重叠加最卡；顶部附近岛还在展开/收起临界反复横跳。修法：①形变只动 transform/opacity，绝不动布局（FLIP 只走合成器，留白瞬间落定、内容层 translateY 同步，不逐帧重排）；②形变 400ms 内壳临时关模糊换实底（.island-morphing .island-shell），不再每帧重算 813 张卡的模糊，落定恢复玻璃；③滚动时岛是 fixed 覆盖层、不参与重排，滚动模糊降级（body.island-scrolling，停稳 140ms 恢复）与形变互斥，切换开始即清掉，滚动每帧不再开关材质；④双列卡片 content-visibility 复核过是生效的（规则直接挂在 #flash-cards-grid > div 上，卡片无行内样式覆盖，固有高 340px 保留），本版不动它；⑤顶部临界滞回（展开 <8px、收起 >48px 死区）与自动切换 200ms 冷却保留，快滑不再反复取消/重开形变。真机以泰英在双列顶部上下快滑为准。未动范围同上。

## v1.72 — 2026-12-11

- **灵动岛取消 FLIP 形变，改淡入淡出+瞬切（青灵，2026-12-11 改；泰英 2026-12-11 真机录屏实测提出“还是不好”）。** 逐帧证据（8 帧，0.00s 138FPS → 1.18s 36FPS → 2.36s 95FPS → 3.54s 138FPS → 4.71s 67FPS → 5.89s 36FPS → 7.07s 58FPS → 8.25s 109FPS）：展开/收起全程两层岛内容上下错位重叠，标题、搜索框、分类按钮、统计行、单词卡全部双份叠在一起，文字糊成一片，根本不是“形变”，是两个岛叠着在闪；帧率反复掉到 36、58、67FPS；v1.70 的“空壳背景层缩放、内容不缩放”仍没起效（有一帧药丸被拉得比 54px 高出一倍）。结论：FLIP 形变这条路在单文件 HTML + WebView 里已经反复修了 v1.67、v1.68、v1.69、v1.70 四版，每版都声称修好、真机都还不好，继续调时序/图层是死胡同。修法（换路子，砍掉形变本身）：①取消 FLIP 缩放整岛/空壳缩放，岛展开/收起不再做“由小变大”的形变动画——收起先 150ms 淡出折叠区（岛仍是展开尺寸，单层淡出、无缩放无重影），再瞬切成药丸；展开先瞬切成展开尺寸（折叠区 opacity 0 起步），再 180ms 淡入；内容只淡透明度，不缩放、不位移、不 FLIP；②形态切换瞬间旧形态整层藏起、新形态再出现，同一时刻 DOM 里只有一层岛内容可见，杜绝重影的根；③标题“专升本700词”+发音 emoji 在两种形态里各放一份（展开 h1 真实文字、药丸 h1::before/::after），切换时随折叠区淡入淡出，不再用独立标题层飞过去——删掉 island-title-layer 与全部 FLIP/标题层/淡入定时器代码，残留的 morph 标识（lastIslandAutoMorph、islandAutoMorphReady）也改名；④外壳 .island-shell 改回静态玻璃背景，不参与任何动画；留白切换时关掉 padding 过渡、与岛同步瞬切，不逐帧重排；切换被打断时清掉淡出类与定时器，不留残留。保留：收起药丸居中、标题完整、分类胶囊、玻璃材质、深色跟随系统、FPS 牌、震动（点按展开/收起震、滑动自动收起不震）、点分类 2 不自动收岛、顶部滞回（展开 <8px、收起 >48px）——只砍形变动画本身。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏。只改 GitHub，空间版不由青灵负责同步。版本号：网页与 APK 同升 v1.72（versionCode 14，webVersion 1.72）。注意：本次只推 main，不触发 Actions 发布，version.json 已写 1.72 而最新 Release 仍是 1.71，包体更新待 Release 后才有效；网页热更新不受影响。

- **语音加载优化：反应力测验弹窗一出来就马上出语音，全站预载再提一轮（青灵，2026-12-11 改；泰英 2026-12-11 提出，电脑端和手机端同修）。** 根因：测验预载从切到测验页（startNewQuiz）才开始，用户一点“▶️ 开始测验”就播，Q1 音频常还没取完——speakText 走 pending 分支要等 Youdao 音频下到能出声，最长等 2.5 秒熔断；且在途只有 4 路，切页前闪卡的高档预载可能已占满位置，Q1 的任务排在它们后面；另外 nextQuizQuestion 是先渲染（render 里立刻自动读当前题）后补接下来 3 题的预载，顺序反了，当前题若被逐出缓存，出声前来不及补。修法：①开局一轮 10 题仍按顺序高档预热，但 Q1、Q2、Q3 再提到队首（倒序调，Q1 最终在最前面），先取马上要读的三题；②第一题开始前遮罩盖着时（renderQuizQuestion 的 isPreStart 分支）把 Q1 再确认一遍高档预载并提到队首，用户在遮罩上停留的每一秒都在给 Q1 取音频；③nextQuizQuestion 改成先补接下来 4 题（含当前题）的高档预载并提队首、再渲染出题；④在途并发 4→6 路，缓存 180→300 条（测验一轮 10 题×3 路 + 闪卡双列一屏十几张卡，180 条来回切模块时会被挤掉）；⑤闪卡与顽固生词本单张模式预热从“当前 + 下一张”加到“当前 + 下两张”，切卡即读不用等。追加（同日，泰英纠正：预载本来就做了，程度要继续提高——提前多预载一些题）：①开局整轮 10 题全部高档预载后，再按倒序全提到队首，Q1 最终在最前面、Q10 在最后；②出第 N 题时把本轮剩下所有题的单词都高档预载上（不只接下来 4 题），再按倒序提队首，当前题在最前面；③一轮打完，报告页立即预载“再测本轮错题”前 3 个错词（该题单已确定；“再测一轮”的词单是点按钮时才随机抽的，点下后 startQuizFromWords 会整轮预载）；④闪卡双列 IntersectionObserver 提前量 1200px→2400px（约提前两屏多），无观察器时兜底预载前 4 张→前 8 张；⑤闪卡与顽固生词本单张模式预热再往后加一张（当前 + 下三张）。并发仍 6 路、缓存仍 300 条上限，Q1 始终队首、不被后题挤后。发音链顺序与熔断不动（有道所选口音 → 有道另一口音 → 百度 → 本地，单路 2.5 秒熔断、失败记 30 秒）；手机端 Via/vivo 无本地语音仍走在线，预载逻辑与电脑端一致，不分平台分支；预载失败不阻塞出题。未动范围：词库（813 词、26 天）、发音链顺序与熔断、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏。只改 GitHub，空间版不由青灵负责同步。版本号不变，仍是 v1.71（versionCode 13，webVersion 1.71），本次为 v1.71 的追加提交。注意：本次只推 main，不触发 Actions 发布，version.json 已写 1.71 而最新 Release 仍是 1.70，包体更新待 Release 后才有效；网页热更新不受影响。

## v1.70 — 2026-12-11

- **灵动岛单层渲染：缩放只作用在空壳背景层，内容层不缩放，形态切换同一时刻只有一层岛可见（青灵，2026-12-11 改；泰英 2026-12-11 真机录屏实测提出“还是灵动岛动画的优化问题”）。** 逐帧证据（4 帧，0.00s 132FPS → 1.29s 130FPS → 2.58s 88FPS → 3.88s 98FPS）：展开/收起中间帧仍是两层岛上下错位重叠，上面一层展开的岛、下面一层收起的药丸/展开内容同时出现，“专升本700词”、搜索框、分类按钮、统计行全部双份叠在一起；0.9s 那帧里 54px 药丸被放大成巨型空椭圆，半个屏幕都是空蓝框；帧率从 132 掉到 88、98；药丸周围还有一圈淡框。根因有三——①v1.69 的缩放仍挂在 #main-header 本身（islandSetMini 里 headerEl.animate），54px 药丸被放大 ~6–13 倍，那个巨型空椭圆就是被放大的整岛，淡入时序调得再好也消不掉它，所谓“外壳只形变”在代码里并没兑现；②island-content-hide 是死代码（全仓库只 remove、从不 add）；③形变被打断时旧 done() 因 token 过期直接返回，island-morphing / island-morph-flat 残留，合成器里留一层展开态的淡影，就是药丸周围那圈淡框。修法（换更彻底的路子，不再调淡入时序）：岛里新增空壳背景层 .island-shell（放 header 最后一个子元素，因 APK 壳注入样式用 #main-header>div:first-child 给内容层加状态栏内边距，壳放第一会抢走这个选择器），玻璃渐变/描边/阴影/高光/深色全部移到壳上，岛本身透明、无边框、无阴影；FLIP 缩放 + 圆角动画只作用在壳上（收起 30px→999px、展开 999px→30px，380ms、过冲 1.04 不变），内容层完全不缩放、不位移，只做 opacity 交叉淡入（展开 65% 处 130ms、收起 150ms）；形变期同一时刻只有一层岛可见——折叠区 opacity 0、真实标题 opacity 0，只留独立标题层单层移动，落定后由真实标题交接；壳 z-index:-1 画在岛背景层、页面内容之上、岛内文字之下（特意不用 position:relative 盖内容层，否则药丸态 h1 的 absolute inset:0 包含块会变成被折叠到 0 高的内容 div、标题错位）；形变开始先清掉残留的 island-morphing / island-morph-flat 与旧动画/定时器，删掉 island-content-hide 死代码，桌面端切换时也清；形变期壳切一次实底、落定恢复玻璃，形变中途不开关；留白仍走 WAAPI translateY。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏。只改 GitHub，空间版不由青灵负责同步。版本号：网页与 APK 同升 v1.70（versionCode 12，webVersion 1.70）。注意：本次只推 main，不触发 Actions 发布，version.json 已写 1.70 而最新 Release 仍是 1.69，包体更新待 Release 后才有效；网页热更新不受影响。

## v1.69 — 2026-12-11

- **灵动岛形变改路子：外壳只形变、内容只淡入、标题单层移动（青灵，2026-12-11 改；泰英 2026-12-11 真机录屏实测提出“这个动态效果合理吗，我觉得并不好”）。** 逐帧证据（9 帧，0.00s 130FPS → 5.71s 46FPS → 6.85s 41FPS → 9.13s 132FPS）：展开/收起中间帧里展开的岛和收起的药丸上下错位重叠，两层“专升本700词”、两层搜索框、两层分类按钮叠在一起像重影；5.71s、6.85s 掉到 46、41FPS，动画明显顿；文字不是跟着岛一起出来，是岛先变、文字后闪出来/错位。根因有三——①FLIP 整岛缩放是错的路子：内容被缩放时文字拉糊、两层内容同时可见必然重影，v1.67/v1.68 的“落定后淡入/中途淡入”都是在给错误路子打补丁，越补越顿；②真根因在 CSS 里：`#main-header.island-morphing h1, .island-content-hide .island-fold { opacity: 0 !important }`，`!important` 声明优先级高于 WAAPI 淡入动画，折叠区在形变全程被强制透明、落定清掉类名后才整块闪出来，这就是“文字顿一下才出来”；③blur(12px) 在缩放时逐帧重算岛后 813 张卡的模糊，是掉到 41FPS 的主因之一。修法（改路子，不再小修小补）：外壳 FLIP 缩放只作用在玻璃壳上，形变前半段折叠区透明度为 0、内容绝不参与缩放；展开内容在形变约 65%（247ms）处开始 130ms 纯 opacity 淡入，落定即交接，收起反向 150ms 淡出；标题“专升本700词”+发音状态 emoji 是形变中唯一移动的元素，用独立标题层、同一 transform 曲线从药丸位置移到展开位置，全程只有一层标题，真实标题在形变 75%（285ms）处与标题层交叉淡入淡出（各 100ms），同一帧标题总透明度约 1；形变期模糊只在边界切一次——开始切近不透明实底 + backdrop-filter:none，落定恢复玻璃，形变中途恒定不开关；形变 400ms→380ms、过冲 1.06→1.04；留白仍走 WAAPI translateY 同曲线滑动，不逐帧重排。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏。只改 GitHub，空间版不由青灵负责同步。版本号：网页与 APK 同升 v1.69（versionCode 11，webVersion 1.69）。注意：本次只推 main，不触发 Actions 发布，version.json 已写 1.69 而最新 Release 仍是 1.68，包体更新待 Release 后才有效；网页热更新不受影响。

## v1.68 — 2026-12-11

- **岛展开文字跟形变同步出来 + 药丸状态圆点换徽章原 emoji + 闪卡双列顶部滚动修卡顿（青灵，2026-12-11 改；泰英 2026-12-11 真机实测提出）。** ①展开文字顿一下（第一优先级）：根因是 v1.67 为修叠字把展开内容压到形变落定后才淡入，落定瞬间大段文字整块闪出来，收起时内容也是瞬间消失；形变 400ms、淡入 160ms、标题层淡出 100ms、真实标题再淡入 160ms 四段串行，加起来像一顿一顿的。修法：文字透明度/位移与岛缩放同一时间轴、同一曲线，从形变开始就同步走，中间无停顿——折叠区（徽章/工具/进度/分类）从形变第 0ms 起按顺序错开 30ms 分层淡入、320ms 内淡完，形变结束时正好交接；真实标题 h1 在形变 75%（300ms）时弹簧已基本到位、与标题层位置只差几个像素，此时交叉淡入淡出（h1 0→1、标题层 1→0，各 120ms），同一帧里标题总透明度约 1，看着是一个标题落稳，不叠字也不顿；收起时折叠区反向 200ms 淡出、药丸标题层 80ms 淡出交接，文字跟着岛一起收走。留白已在 v1.67 改成形变开始前瞬间切目标值 + WAAPI translateY 同曲线滑动，不再逐帧重排，核对过不是顿的来源，这版没动它；形变被打断重开时残留的淡入定时器/动画一并取消，清理只跑一次。②药丸发音状态颜色没对齐：根因是展开徽章 updateEngineBadge 用的是 emoji 圆点（🟢 有道 / 🔵 百度 / 🟡 离线），v1.67 药丸却用 CSS ● + 自配色值（#047857/#2563eb/#b45309），色相与 emoji 对不上。修法：药丸 h1::after 与形变期标题层 .mini-audio-status 直接用徽章同一套 emoji（🟢 有道 / 🔵 百度 / 🟡 离线 / 🟡 无声，离线与无声以文字区分），不再给圆点配任何颜色，深色模式同理；展开徽章本身不动；状态仍跟发音链实际出声路径走。③闪卡双列顶部上下滑卡顿（发音闪卡背诵模块，分类 3，双列视图，页面太长，顶部附近最明显）：根因有三——岛本身大面积 backdrop-filter 在滚动时每帧重算下面 813 张卡的模糊，v1.65 的 content-visibility 只省了离屏卡的渲染、没省岛模糊本身的重算；顶部附近岛在展开/收起临界（10px/36px）反复横跳，滚动监听每帧都可能取消/重开一次 400ms 形变；双列长列表 + 岛形变同时发生。修法：滚动时岛临时关模糊、底色换近不透明实色（body.island-scrolling），停稳 140ms 后恢复玻璃，形变期不切换材质；顶部临界加滞回——展开 <8px、收起 >48px，中间 8–48px 死区不横跳，自动形变之间至少隔 200ms；content-visibility 复核过是生效的（规则直接挂在网格子元素上，卡片无行内样式覆盖，固有高 340px 保留），这版没动它。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏。只改 GitHub，空间版不由青灵负责同步。版本号：网页与 APK 同升 v1.68（versionCode 10，webVersion 1.68）。注意：本次只推 main，不触发 Actions 发布，version.json 已写 1.68 而最新 Release 仍是 1.67，包体更新待 Release 后才有效；网页热更新不受影响。

## v1.67 — 2026-12-11

- **更新日志排版美化 + 药丸状态颜色核对 + 岛动画修重影掉帧 + 震动补全 + 切分类 2 不再自动收岛（青灵，2026-12-11 改；泰英 2026-12-11 真机截图/录屏/实测提出）。** ①更新日志排版：根因是 v1.63 起卡片直接 setText(CHANGELOG.md 原文），井号标题、双星号粗体、短横线列表全露在界面上，与玻璃主题不搭。修法：MainActivity 新增 markdown 渲染（parseChangelogEntries / changelogEntryCard / renderChangelogInline），按版本号加日期的标题行切条目，每条一张玻璃小卡——头行版本号 17sp 加粗深色 + 日期 12sp 弱化灰色；正文粗体标记变粗体、行内代码变圆角浅底小胶囊、短横线开头的行变圆点列表、空行分段、行距 1.4；每条开头的加粗标题里括号内的署名与提出者备注抽出来，弱化成卡片底部 11sp 小字脚注，不占正文；源码符号绝不进界面，没配对的标记按原文照显，不丢字。CHANGELOG.md 本身源码格式不动，只改弹窗渲染；懒加载保留（先 3 条、下拉逐批、底部“已显示 X / 共 Y 条”）。检查更新、关于两个弹窗按同一套视觉整理一遍（关于拆成加粗标题行 + 版本行 + 正文，正文行距 1.4；检查更新两层状态行之间加 8dp 间距），文案、按钮、流程不动。②药丸发音状态颜色核对：v1.66 药丸写的是绿点有道/黄点百度/灰点离线，与展开徽章原色对不上——徽章（updateEngineBadge，v1.57 就有）原文是有道 🟢 绿点+翡翠 pill、百度 🔵 蓝点+翡翠 pill、离线 🟡 黄点+琥珀 pill、无本地语音 🔇+琥珀 pill，v1.66 把百度写成琥珀、离线/无声写成灰是自创配色。这次按徽章的圆点色改回：有道绿、百度蓝、离线黄、无声黄（离线与无声以“离线/无声”文字区分，徽章本身也是同色只以文字区分）；深色同步换浅色；状态仍跟发音链实际出声路径走，形变期标题层带状态同步移动、落定后药丸真实状态交接的做法不动。③岛动画修重影与掉帧（泰英真机录屏：展开 106FPS→60FPS，形变中间帧内容重影/文字叠字、下面单词卡跟着闪/位移）：根因有三——展开内容隐藏带 0.10–0.16s 淡出过渡，形变头 100ms 里内容一边淡出一边被 FLIP 缩放，缩小的重影字叠在标题层和搜索框上；展开 260ms 就提前淡入内容，标题层还在半路飞，同一帧两个“专升本700词”错位重叠；接近顶部时留白 padding-top 带 0.44s 过渡，形变每帧都重排下面 813 张卡。修法（借鉴开源 FLIP 指南与 motion-primitives 的做法：只动 transform/opacity、图层分离、子内容交叉淡入不参与缩放）：形变期内容瞬间隐藏（transition: none），只留标题层一层文字；折叠区落定后才淡入，真实标题等标题层完全消失后再淡入，杜绝叠字；留白改走与形变同曲线同时长的 WAAPI translateY（padding 瞬间切目标值，内容用 transform 滑过去），不再逐帧重排；形变 440ms→400ms、过冲 1.10→1.06，岛外壳、标题层、留白三者同一时长同一曲线；backdrop-filter 全程恒定不动。④震动补全（标准 16ms 单次、70ms 去重，岛里可关；发音播放本身仍不震，只震按钮按下那一下）：根因是 v1.65 中央处理器把 speakText/speakTriple/连读按钮整个排除在外，读单词/慢速跟读/连读3遍/顺序连读开始暂停停止全没震感；带 onclick 的非按钮点按目标（测验模糊盖子、盲测揭示卡片、词库下拉行、弹窗背景）closest 只认 button 也漏了；岛点按展开/收起更从没调过 haptic()，v1.65  changelog 里“岛展开/收起”那句是写错了。修法：撤掉发音排除、中央处理器再认 `[onclick]`；点药丸展开、点岛收起、点空白收起各加一震，滑动自动收起不震（泰英纠正）；测验“▶️ 开始测验”按钮再显式震一下兜底（只从该按钮调），模糊选项点盖子揭示也震；原生兜底菜单（检查更新/更新日志/关于）三个菜单项与菜单按钮各补一震。⑤切分类 2 自动收岛：根因是 switchTab 按页签各记各的滚动位置切到 2（26 天打卡计划，长列表）时 scrollTo 回到该页签上次滑到的位置（常 >36px），随后到来的滚动事件进 auto 规则就把岛收成药丸；1/3/4/5 上次位置都在顶部附近才没事。修法：胶囊点按切签时若岛是展开的，切完记成 manual-open、基准记落点 scrollY，滚动事件到时位移为 0 不收起，之后用户再滑 ≥12px 才回 auto；jumpToTab（跳转收起）不受影响。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏。只改 GitHub，空间版不由青灵负责同步。版本号：网页与 APK 同升 v1.67（versionCode 9，webVersion 1.67）。注意：本次只推 main，不触发 Actions 发布，version.json 已写 1.67 而最新 Release 仍是 1.66，包体更新待 Release 后才有效；网页热更新不受影响。

## v1.66 — 2026-12-11

- **收起药丸加发音路径状态（青灵，2026-12-11 改；泰英 2026-12-11 提出）。** 收起的药丸在“专升本700词”后面加一个小状态，样式照搬展开时已有的徽章“● 有道真人在线发音就绪”那种圆点+短文字：绿点“有道”（当前发音走有道真人）、黄点“百度”（走百度翻译语音）、灰点“离线”（走本地离线机读）。状态跟发音链实际出声路径走，不是只看设置里的口音：展开徽章每次切换路径时药丸状态同步变（有道所选/另一口音成功→有道，百度成功→百度，回落本地→离线），发音失败回落切换时同步变；首次打开未发过音前默认显示绿点“有道”，与展开徽章“有道真人在线发音就绪”一致。Via/vivo 等不暴露 speechSynthesis 的浏览器里本地语音根本发不出声，不算“离线就绪”——此时药丸显示灰点“无声”，展开徽章同步显示“本地语音不可用”，不谎称离线。药丸宽度 182px→198px，标题完整不截断、仍居中，状态不挤标题；形变期独立标题层也带同一状态，落定后由药丸真实标题交接；展开岛里的原徽章不动；深色模式三色点同步换浅色。未动范围：词库（813 词、26 天）、发音链顺序与熔断/预加载规则、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏。只改 GitHub，空间版不由青灵负责同步。版本号：网页与 APK 同升 v1.66（versionCode 8，webVersion 1.66）。

## v1.65 — 2026-12-11

- **三个弹窗改高不透明磨砂玻璃 + 大部分 UI 交互加震动反馈（青灵，2026-12-11 改；泰英 2026-12-11 提出）。** ①弹窗（青灵澄清后按泰英定稿）：检查更新、更新日志、关于（含下载进度弹窗）保留液态玻璃观感（渐变、高光、描边、圆角），但底改高不透明——浅色约 96-98% 不透明浅蓝、深色同理深蓝，再加 0.55 深色遮罩，视觉上是“实心磨砂玻璃”，下面页面内容不可辨认、文字清晰；更新日志里每条版本小卡的不透明度同步抬高。岛本身保持液态玻璃不动。②震动反馈（对齐小说阅读器 v2.1.12/v1.0.11 的做法）：查清 700 词壳现状——此前壳无 VIBRATE 权限、网页无任何震动调用，WebView 里 navigator.vibrate 常静默失效；现加原生桥接 `ZSB700App.vibrate(ms)`（VibratorManager + USAGE_TOUCH 单次脉冲，API 31 以下走 Vibrator），网页统一经它震，浏览器里无桥接时回落 navigator.vibrate，不支持静默跳过。覆盖点位：岛展开/收起、分类胶囊切换、工具按钮（口音/备份/深色/帧率/检查更新/更新日志/关于）、单词卡翻页与切换、测验选项点击、打卡勾选、弹窗内按钮、岛内“震动”开关；全部单次一下、不连震，标准 16ms，70ms 内去重防双震；发音播放（读单词/连读/慢速跟读）不额外震。岛工具行新增“📳 震动”开关（默认开，存在本地 `zsb700_haptics`，不进学习存档）。③发音闪卡双列视图上下滑卡顿（泰英 2026-12-11 实测后提出，怀疑页面太长）：诊断——长度确实是主因，但不是长度本身，而是 813 张卡全量进 DOM 且无离屏跳过：双列视图最终把 813 张单词卡全塞进页面，滚动时浏览器要重排/重绘整片卡；雪上加霜的是发音预加载的 IntersectionObserver 每追加一批卡（12 张）就 disconnect 全量再重新观察全部，最多 813 张，追加过程是 O(n^2) 的观察器抖动，滚动中途也在抢主线程；岛的大面积 backdrop-filter 模糊在滚动重绘里也占一份。滚动监听本身查过是好的（已是 rAF 节流、岛收放只在越过阈值时触发一次，不在滚动中途反复改）。修法：离屏单词卡加 `content-visibility: auto` + 约 340px 固有高（滚动高度不跳，卡片内容/发音/双列单张选择记忆都不变）；预加载观察器改为只观察新卡，复用卡只更新序号不再重复 observe；岛材质全程恒定不切换（不拿闪烁换帧率）。④双层更新逐链路核对（泰英 2026-12-11 要求像小说一样）：网页热更新链路完整（启动 3 秒自动查 + 手动查，拉 raw index.html、校验、备份进度/主题、立即重载新页、进度原地恢复，离线失败自动检查静默、手动提示），补两处缺口：热更新完的提示文案之前写“下次打开就是新版”但实际已立即重载，改成“正在载入新版”；网页和包体同时有新版时，点了热更新会把 APK 更新按钮一起关掉，改成热更新完 1.5 秒后再查一次，把 APK 按钮补回来。APK 包体链路完整（直链 releases/latest/download，不走 GitHub API；下载进度条显示；下完自动拉起系统安装；未知来源授权有兜底、授权回来自动继续安装；v1.64 固定签名后不再冲突）。弹窗一次分清两层（🌐 网页 vX / 📦 包体 vY，各自已最新或有新版，按钮对应动作）。未动范围：词库（813 词、26 天）、发音链与预加载、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏。只改 GitHub，空间版不由青灵负责同步。版本号：网页与 APK 同升 v1.65（versionCode 7，webVersion 1.65）。

## v1.64 — 2026-12-10

- **修应用内更新安装冲突：APK 改固定签名（青灵，2026-12-10 改；泰英 2026-12-10 实测 v1.63 应用内更新失败报“与现有软件冲突”后提出）。** 根因：仓库一直没有 signingConfig，GitHub Actions 每次构建 debug 包时现生成一把临时调试钥匙，每一版 APK 的签名都不同；安卓系统不允许不同签名的包覆盖安装，所以应用内下好新版一装就报冲突，只能卸载重装（v1.63 更新日志里“同为 Actions 签名、可覆盖安装”的说法是错的，特此更正）。修法：生成一把固定发布钥匙（本地保管，不进仓库），构建改走 release 包并用这把钥匙签名，钥匙与密码只经 GitHub Secrets 传入构建；secret 缺失时构建直接报错失败，绝不静默退回临时钥匙，防止再犯。注意：本版换成固定钥匙，与已装的 v1.63 签名仍不同，**仍需最后一次**备份存档、卸载旧版、安装 v1.64 并导入存档；从 v1.64 起每一版都是同一把钥匙，之后应用内更新可直接覆盖安装、进度原地保留，不用再卸载。未动范围：词库（813 词、26 天）、网页功能与界面、发音链、存档格式与跨版本兼容、双层更新逻辑、电脑端。只改 GitHub，空间版不由青灵负责同步。版本号：网页与 APK 同升 v1.64（versionCode 6，webVersion 1.64）。

## v1.63 — 2026-12-10

- **更新日志懒加载 + 三个弹窗玻璃化 + 展开岛顶部收紧 + 双层更新（青灵，2026-12-10 改；泰英 2026-12-10 实测 v1.62 后提出）。** ①更新日志懒加载：日志只会越来越长，App 内打开更新日志不再一次全渲染——按版本条目切分，打开只显示最近 3 条，往下拉接近底部再逐批加载 3 条，需要多少加载多少，底部常驻“已显示 X / 共 Y 条”，关掉重开回到最近 3 条；条目内容不截断，在线拉取/离线内置的链路不变。②检查更新、更新日志、关于三个界面改成与玻璃岛同风格：浅蓝半透明渐变玻璃底、大圆角、白色描边、胶囊按钮（主按钮实蓝、次按钮浅蓝），深色跟随系统换深蓝玻璃；下载 APK 的进度弹窗同风格；功能逻辑（检查流程、下载安装、关于内容）不动。③展开岛顶部空隙收紧：网页端岛内顶部内边距 13px→10px；App 壳此前还会往岛内再塞一层状态栏高度的内边距（展开后上方文字离岛边框太远的真因），手机端取消这层（岛的 top 已含安全区），电脑宽度顶栏保留；同时修岛底压住内容卡（泰英真机截图：浏览器正常、App 里岛底盖住内容卡顶部）——根因是内容留白只算岛高+22、没算岛 top 的安全区偏移，且壳注入三按钮撑高岛后留白量测没同步；现在留白按岛底实测位置+12 计算、药丸留白按 top+54+12，壳注入三按钮后主动回调网页重量留白，岛底与内容贴合不重叠不留大空；注入三按钮与工具按钮同排紧凑排版（内边距收紧）。④双层更新（对齐小说阅读器）：启动后自动检查一次，网页热更新（拉新版 index.html 直接应用、不用重装、进度不动）与 APK 包体更新（直链下载 ZSB700.apk 调起系统安装，不走 GitHub API 防限流）合并成一个弹窗，分清两层状态（🌐 网页 vX / 📦 包体 vY，各自已是最新或有新版，按钮对应动作），不叠两个提示；离线/检查失败/已是最新时自动检查静默不打扰，点过“以后再说”的同一版本不再自动弹，手动“检查更新”照常查两层；v1.62 起同为 Actions 签名，后续包体可覆盖安装。未动范围：词库（813 词、26 天）、发音链与预加载、存档格式与跨版本兼容、测验/闪卡/错题逻辑、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏。只改 GitHub，空间版不由青灵负责同步。版本号：网页与 APK 同升 v1.63（versionCode 5，webVersion 1.63）。

## v1.62 — 2026-12-10

- **专门针对手机移动端的一次更新：顶栏改悬浮液态玻璃原子岛 + 深色跟随系统 + 帧率开关 + 修更新日志闪退（青灵，2026-12-10 改；泰英 2026-12-10 逐项实测反馈后批准上传并打包）。电脑端完全不动。** ①手机顶栏（<1024px）：原顶栏内容一个不少（徽章、标题、美音/英音、备份/导入、深色、打卡/掌握/错题数据、进度条、1-5 分类），整块改成悬浮圆润的浅蓝液态玻璃岛，无深蓝块/白条分栏；1-5 分类改椭圆胶囊浅蓝按钮，选中态最实最醒目，进度次强调，标题/徽章/工具弱化一档（学习为主的强调层级）。②收起规则：离开顶部一小段就准备收起、累计滑过约 36px 收成居中小药丸，只完整显示“专升本700词”且上下正中，与滑动快慢无关；中途点药丸展开后继续滑动（任一方向）自动收回，再点岛或点页面空白也收，点分类等按钮不误触；展开是覆盖层不推页面，接近顶部收起/展开时内容同步上拉/下移贴合岛底不留空白，滑回顶部自动展开。③动态对齐小说阅读器灵动岛：FLIP transform 形变 440ms 轻微过冲、材质全程恒定不开关模糊（修掉动画期关模糊造成的模糊/清晰跳闪）、标题独立层全程可见不出现无字空壳、展开内容在形变约六成时开始淡入落定即显示（修展开后顿一下才出文字）、弹性收敛。④深色三档循环：默认跟随系统（实时监听系统深浅变化，旧手动记录迁移掉），点按钮循环浅色/深色/跟随系统，按钮文案显示当前档。⑤菜单工具排新增“帧率”开关：点开右上角显示实时帧率牌（默认关，独立本地记录，不进学习存档），方便真机判断流畅度。⑥修更新日志闪退真根因：v1.61 误诊为弹窗时机，实际是 `MainActivity.kt` 桥接函数 `AppBridge.showChangelog()`（第 482 行）内部 `runOnUiThread { showChangelog() }` 解析为调用自身而非外层弹窗函数，无限递归撑爆栈；改成 `this@MainActivity.showChangelog()` 一行。未动范围：词库（813 词、26 天）、发音链与预加载、存档格式与跨版本兼容、测验/闪卡/错题逻辑、单词卡按钮强调关系、朗读短语按钮（对比度仍待泰英定夺）、电脑端顶栏与收起逻辑。只改 GitHub，空间版不由青灵负责同步。版本号：网页与 APK 同升 v1.62（versionCode 4，webVersion 1.62）；本次 APK 由青灵打包，签名与朋友上一版不同，无法覆盖安装，需卸载旧版后安装新版并导入存档（泰英确认存档常在手机/电脑间迁移，无所谓）。

## v1.61 — 2026-12-10

- **修 APK 顶栏白条和滑动重影 + 更新日志闪退 + 启动慢（泰英 2026-12-10 实测 v1.60 报的三处，本地编）。** ①顶栏白条：病因是 v1.60 注入的 CSS 把物理像素直接当 CSS 像素用——状态栏约 150 物理像素被当成 150 CSS 像素，高密度屏上渲染出来约 420 物理像素；而且内边距加在 `#main-header` 自己身上，它自己的底色是白色（bg-white），内边距那块就露白。修法：状态栏/导航栏高度先除以 density 换成 dp 再注入；内边距改加到顶栏里面第一层 div（蓝色渐变那层）上，蓝底从屏幕最顶一直铺下来，内容刚好落在状态栏下面，没有白条。②滑动重影：同一个单位错还把“展开菜单”悬浮按钮顶到屏幕中间、悬浮条浮得老高，顶栏收起那 0.3 秒的滑动动画里，按钮、状态栏图标和顶栏文字叠在一起糊掉；单位改对后悬浮按钮回到右上角，滑动就是网页自己那套收起动画，干净了。③更新日志闪退：病因不是 JS 桥接线程（查过 v1.60 的 dex，三个桥接方法都包了 runOnUiThread，线程是对的），而是以前先在后台拉完 CHANGELOG.md 才弹窗，raw.githubusercontent 在国内常要等好几秒甚至 8 秒以上，用户等半天切走后、弹窗正好撞上 Activity 已退出，show() 抛 BadTokenException 直接闪退。修法：点一下立刻弹窗（这时 Activity 一定还活着），先显示“正在加载…”，拉完再把文字填进去；拉日志的超时改短（5 秒连不上、8 秒读不完就走内置那份）；所有弹窗（检查更新、关于、下载 APK 的进度弹窗）都加了同一层保护：弹之前先确认 Activity 还活着、show() 包 try/catch，弹不出就 Toast 告诉一声；Toast 自己也改成不管谁调都先切回主线程。④启动慢：病因是启动页一直在等 onPageFinished，而页面 813 张卡全量渲染 + 发音预加载的音频会拖住 load 事件好几秒（预加载的音频是 load 事件要等的子资源，慢网下尤其久），启动页就一直盖着干等。修法：首屏画出来（onPageCommitVisible）就淡入、把顶栏按钮也装上，预加载在后面继续跑，不挡人看页面；兜底从 5 秒改成 3 秒；WebView 自己的底色也先设成跟网页底色一样的颜色，过渡不闪白。发音预加载本身是网页内部的逻辑，没动 index.html，所以没法把它挪到进去之后做——现在首屏一出就进，预加载在后台跑，体感上已经不挡事了。版本号：APK v1.61（versionCode 3），同一把 keystore 签名（v1.60 那把），直接覆盖安装，不用再备份卸载。

## v1.60 — 2026-12-10

- **APK 打开体验优化：启动页 + 全屏沉浸 + 入口融进网页顶栏（泰英 2026-12-10 要求，本地编译，不走 GitHub Actions）。** ①启动页：打开 App 不再白屏，先显示启动页——空间的日历图标（蓝顶白底、灰色数字 12）居中，下面是“专升本700词”+ 小字“网课配套背单词系统”+ 加载转圈，网页加载完再淡入；启动页底色跟随系统深色/浅色，跟网页底色对得上（浅色 #F8FAFC、深色 #0F172A）；加载回调 5 秒不来也会自动收掉，不会把人关在启动页外面。②全屏沉浸：单独的原生顶栏整个去掉，状态栏和导航栏都改透明，WebView 从屏幕最顶一直铺到最底（edge-to-edge），上下都不留黑边、不留一截松垮的蓝条；状态栏和导航栏高度用代码量出来告诉页面，网页顶栏、悬浮按钮和底部内容按这个留内边距，内容不会被系统栏盖住点不到。③入口融进网页顶栏：“检查更新 / 更新日志 / 关于”三个入口不再放原生栏里，运行时注入到网页自己的顶栏里，站在“备份/导入”按钮旁边、跟它一个样式（字号、颜色、间距都一样），顶栏收起来它们就跟着收起来；“关于”里写了网页和 APK 的版本号、作者 TaiYing 和项目地址；注入失败有兜底：重试 3 次还装不上，右下角会出现一个“菜单”按钮，三个功能都在里面，不丢。返回键、备份导出/导入、顺序连读自动出声这些原有功能一个没动；`index.html` 的功能和词库一点没动，内置的还是 v1.58 网页。版本号：APK v1.60（versionCode 2）。构建改成本地编（泰英定）：本地装 JDK 17 + Android SDK 后直接编出 APK 再传到 Releases，不走 GitHub Actions 编译。

## v1.59 — 2026-12-10

- **新增安卓 APK（泰英 2026-12-10 要求做，离线优先 + 应用内更新，一步到位）。** 原生 WebView 壳，源码在 `android/`（Kotlin，包名 `com.taiying.zsb700`，minSdk 24，versionCode 1、versionName 1.59），构建与发版走 `.github/workflows/build-apk.yml`（push 到 main 自动构建、产物挂在 Actions 上；打 tag `apk-v1.59` 或手动触发勾选发布就自动发 Release，APK 文件名固定为 `ZSB700.apk`）。①离线能直接打开用：APK 里内置了当前最新版网页 `index.html`（v1.58，青灵今早刚推的那版，功能和词库一字未动，813 词、26 天不变）；Tailwind 不走在线 CDN，WebView 拦截 `cdn.tailwindcss.com` 的请求、用内置的同一份 Play CDN 脚本本地返回，离线打开样式照常、不是裸样式；发音离线时走页面已有的本地语音兜底，在线时走有道真人声。内置的网页、Tailwind 脚本与更新日志在构建时由 `android/tools/prepare-web-assets.py` 从仓库根目录原文件现组装进 APK（`index.html` 569KB、`tailwind.js` 407KB，connector 单次调用传不上去，所以不直接进仓库，构建产物、不进仓库）；②应用内“检查更新”按钮：点一下同时查两种更新——网页内容更新从 GitHub 拉最新 `index.html`，校验通过后存进 App 内部存储，下次打开就是新版，不用重装 APK，更新前先把学习进度（localStorage，key 还是 `zsb700_progress_schema_v3`）读出来、换页后补写回去，进度不丢；APK 包体更新从 Releases 拉最新 `ZSB700.apk`，应用内下载后调起系统安装（Android 8+ 走“允许安装未知应用”授权，要 `REQUEST_INSTALL_PACKAGES` 权限和 FileProvider）。③应用内“更新日志”按钮：点开显示各版本改了什么，在线拉最新的 `CHANGELOG.md`，离线显示内置的那份。④更新接口一步到位走不限流直链，不走 GitHub API（拉多了会报 403 限流，之前朋友别的项目踩过这个坑）：查新版读仓库根目录的 `version.json`（`apkVersionCode` / `apkVersionName` / `apkFileName` / `apkDownloadUrl` / `webVersion` / `webDownloadUrl` / `changelogUrl` / `releaseNotes`），走 Pages → raw → jsDelivr 三选一；下 APK 走 `releases/latest/download/ZSB700.apk` 直链；下网页、拉更新日志都走 raw 直链。Workflow 发 Release 仍用 Actions 自带的 GITHUB_TOKEN，那是服务端操作，不影响 App 端限流。⑤图标沿用空间的日历图标（蓝顶白底、灰色数字 12，呼应 26 天打卡计划），没另外画蓝底白字 700；图标是二进制、push 传不了，所以仓库里以 base64 文本存在根目录 `app-icon.webp.b64`，构建时 `android/tools/generate-icons.py` 现解现转各密度 mipmap 和自适应图标前景，背景用协调的浅蓝灰。⑥备份导出、导入在 App 里都能用：页面导出 JSON 是 Blob 下载，WebView 接不住 blob，App 在运行时注入一段桥接把它转交给原生保存到“下载/ZSB700”；导入选文件走系统文件选择器；返回键先回退网页历史再退出；顺序连读自动出声不用等手势。README 加了“安卓 APK 下载安装”一节（下载、安装、离线、两个按钮、直链设计、进度存储、更新办法都写清楚了）。只改 GitHub，空间版不动（空间本来就有自己的一套，这次只给 GitHub 这边加了个安装入口）；`index.html` 本身的功能和词库一点没动。

## v1.58 — 2026-12-10

- **双列滚动点读发音预加载再优化，有道真人音优先（青灵，2026-12-10 提/改；泰英 2026-12-10 在电脑双列视图实测：滚动时点发音有时要等一会儿才出声，确认方案后授权只优化发音预加载，按钮样式是朋友昨天已改好的、不动）。** 根因：双列预加载提前量只有 200px，电脑滚得快，卡刚露头就点时音频还没取好；预加载队列先来先取，快速滚动攒下的已划过卡片排在当前卡前面；点到的音频正在预加载时，代码先轮询等最多 1.2 秒、等不到再重复取一条一样的；“取好了”要等整段音频可播完（canplaythrough）才算就绪；缓存上限 60 条，双列一屏十几张卡加短语很快挤满、滚回去要重取；取失败被永久记住，一次网络抖动这个词整场降级。修复：双列预加载提前量 200px→1200px（约一屏多），离屏幕近的卡先取；高档队列超过 48 条丢最旧的（已划过的卡），不堵当前卡；鼠标悬停/按下卡片时把该词提到预加载队首；点读时排队中的该词插队立即取，正在取的直接播那一条、不再等 1.2 秒后重复取，2.5 秒没出声才熔断；就绪判定改 canplay（能出声就算取好）；缓存上限 60→180 条，先清低档短语的规则不变；给有道、百度域名加 preconnect 预连接；取失败只记 30 秒、过期重试有道。发音链顺序一点没动（有道所选口音真人音 → 有道另一口音 → 百度 → 本地机器声，实在不行才降级），每路 2.5 秒熔断、点读只停低档预加载、单词高档/短语低档两档规则、按钮样式、词库、进度、存档格式一点没动。只改 GitHub，空间版不由青灵负责同步。

## v1.57 — 2026-12-09

- **修 GitHub 反应力测验多选词库不打乱（泰英 2026-12-09 23:05 报：勾第一天、第二天、第三天三个词库点开始后，题目按单词表顺序来，第一题总是 abandon，测了两三次都这样；已证实，23:08 确认“就这样修”）。** 根因在 startNewQuiz()：`const selectedWords = scope === "ALL" ? pool : shuffleArray(pool);`——scope 是隐藏下拉框 #quiz-scope-select 的值，勾方框多选只改 quizBankMulti，不改下拉框的值，所以多选时 scope 仍是默认 ALL，走了“不打乱”那支；多选并起来的 pool 是按天、按单词表顺序拼的（Day1 顺序 + Day2 顺序 + Day3 顺序），就原样出了题。探针复现：多选 DAY_1/2/3 连开 3 轮，每轮 96 题，前 5 题都是 abandon、aboard、abroad、board、broad，顺序与词库并集原顺序完全一致。修复：把那行改成每次都打乱，即 `const selectedWords = shuffleArray(pool);`——已打乱过的 ALL 那 10 题再打乱一次仍是随机的，没有任何影响；单天测验和 ALL 随机抽题的行为保持不变。题库并集去重、聪明干扰项、选项内打乱、计时、发音预加载、错题本、词数据、进度、存档格式一点不动。只改 GitHub，空间随后同步。

## v1.56 — 2026-12-09

- **读单词改成跟慢速跟读一样、慢速精听和朗读短语改成一样大（泰英 2026-12-09 22:52 两条语音，做成 v1.56；只改按钮平时静态的样子）。** ①单词卡片发音按钮栏里（🔊 读单词、🐢 慢速跟读、🔁 连读3遍），“🔊 读单词”由深蓝实底（bg-[#1e3a8a] 白字）改成跟旁边“🐢 慢速跟读”一样的浅色样式（浅蓝底 bg-blue-50、深蓝字 #1e3a8a、蓝边框 border-blue-200，尺寸也一致 px-3 py-2 sm:px-3.5 sm:py-2.5）；“🔁 连读3遍”一点不动，仍是深蓝实底，整排只有它着重强调。读单词的发音功能与 .speaking-now 发音状态不动；慢速跟读不动。②短语栏里“🐢 慢速精听”和“🔊 朗读短语”：核对后 GitHub 上 v1.55 已把朗读短语改到跟慢速精听一个大小（px-3 py-1.5、text-xs sm:text-sm），这次只把圆角也统一成一样的（rounded-xl → rounded-lg）。朗读短语的颜色（琥珀底白字）一点不动——白字琥珀底对比度约 2.2:1 的问题他还没定夺，这次不修颜色。连读3遍的 .speaking-triple 发音状态、朗读短语的 .speaking-now 发音效果、慢速精听、词数据、进度、存档格式不动；深色模式下浅蓝底沿用已有规则（慢速跟读同款 class，深色模式表现一致）。只改 GitHub，空间随后同步。

## v1.55 — 2026-12-09

- **连读3遍按钮平时就醒目、朗读短语按钮改小一档（泰英 2026-12-09 22:19 纠正第 22 项的做法，22:21 确认：连读3遍不加大、就和旁边按钮一个大小，但要醒目一点；朗读短语改小一档）。** 背景：v1.54 只改了读三遍时按钮的发音状态（.speaking-triple 深蓝强脉冲，只有读的那几秒才亮），按钮平时还是原来那个小灰按钮，朗读短语还是原来那个大号琥珀色按钮，所以泰英看 GitHub 和空间都觉得没改。这次改按钮平时静态的样子：①单词卡片发音按钮栏里“🔁 连读3遍”由小灰底（bg-slate-100、灰字）改成深蓝底白字实底（bg-[#1e3a8a]，跟“读单词”那个深蓝一致），尺寸一点不动（px-3 py-2 sm:px-3.5 sm:py-2.5、text-xs sm:text-base，还是和旁边按钮一个大小），在那一排里一眼能看到；②“🔊 朗读短语”由大号改小一档（px-4 py-2 → px-3 py-1.5，text-sm sm:text-base → text-xs sm:text-sm，跟旁边“慢速精听”一个大小），颜色保持琥珀色不变。入门指南里 employ 那个深蓝“连读3遍”按钮本来就是深蓝实底，不用动。v1.54 的读三遍发音状态（.speaking-triple 深蓝强脉冲，读完恢复、被打断摘掉）保留；不加“第 1/3 遍”计数文字；单词本身不动；朗读短语按钮的发音效果（.speaking-now）不动；其他按钮（读单词、慢速跟读、慢速精听）不动；深色模式下深蓝底沿用已有规则（html.dark 下 #2563eb，白字对比度够），琥珀色按钮颜色没变。只改 GitHub，空间随后同步。

## v1.54 — 2026-12-09

- **闪卡单张/双列视图记住上次的选择 + 读三遍按钮的发音状态做更醒目（泰英 2026-12-09 20:28 提的两点，20:30 确认两边都要、20:32 确认读三遍只动按钮本身；两项合一个版本）。** ①视图保留：第一次点进闪卡默认单张卡片；切成双列后，再点到二、四或其他地方、又点回来，保留上次选的（单张就单张、双列就双列）；只有把浏览器从后台清掉、重新打开，才回到默认单张。做法是把选择存进 sessionStorage（setFlashViewMode 时写；打开页面时先读它，没有才默认单张；启动时胶囊也跟存的值一致，存双列就亮双列）。只做闪卡的视图切换，错题本的单张/双列切换不动；首次打开默认单张的行为不动；词数据、进度、存档格式不动。②读三遍更醒目：点“连读3遍”时按钮一直亮着强化发音状态（.speaking-triple：更深的蓝 #1e40af + 更大的呼吸光圈 + 更快一点的脉冲 0.8s），遍与遍之间的 320ms 间隔也不熄，读完恢复；中途被别的发音打断时 stopAllAudio 一起摘掉，卡片复用时也清掉；不加“第 1/3 遍”这类计数文字；单词本身不动；“朗读短语”按钮的视觉效果（.speaking-now）一点不动。两处“连读3遍”按钮（单词卡片里的小灰按钮、入门指南里 employ 那个深蓝按钮）行为一致。只改 GitHub，空间随后同步。

## v1.53 — 2026-12-09

- **修 GitHub 手机端反应力测验点模糊盖子直接选了答案（泰英 2026-12-09 19:55 在 GitHub 手机端实测：选项模糊，点一下应该先显示选项，现在直接把答案选了；空间那边是好的、没有这个情况）。** 根因是点透：选项外层挂了 onmousemove="revealQuizOptions()"，手机点一下时浏览器会补发一套鼠标事件，mousemove 先触发就把盖子藏掉，紧接着的 click 按派发时命中测试，盖子已不在，落到刚露出来的选项按钮上直接答题。现在悬停揭示改成 onpointermove 且只认 pointerType === 'mouse'，触屏点的合成 mousemove 不再触发揭示，手机点盖子时 click 仍落在盖子上、只显示选项；另加 300ms 揭示锁，万一同一次点击穿透过来，handleQuizAnswer 直接忽略、不算答题；新题渲染时揭示锁清零。电脑鼠标悬停显示选项照常，下一题重新盖上模糊，计时器不受影响（揭示那一下不停表，只有真正答题才停表）。只修 GitHub，空间不动（空间本来就是对的，修完两边行为一致）。

## v1.52 — 2026-12-09

- **语音加载优化：单词弹出来就马上出声（泰英 2026-12-09 16:09 在 GitHub 网页版上实测：语音加载有时候还是慢，新单词已经出现好几秒了，语音才加载出来；当时在听反应力测验，顺序连读可能也有同样问题；16:12 授权：语音多加载、提前预加载，顺序连读、反应力测验优先保证单词当时弹出来就马上把读音发出来；GitHub 改好后空间也改成一样的，两边完全同步）。** 根因是 v1.46 的“点读优先”把预加载全停了：每次发音（测验每题自动读、连读每词一读）都会删光所有还没取好的预加载，建轮时预热的本轮题目、连读“提前 4 张”的努力全白费，轮到那张词时只能现取——有道慢就等 2.5 秒熔断再降本地，单词已经在屏幕上晾了好几秒。现在预加载分两档：单词走高档（马上要自动读的），短语、考点解析、弹窗走低档，单词先取好、短语慢慢补；发音时只停低档预加载，高档单词预加载留着，不会被自己的自动读删光；低档队太长时丢最旧的；另外给单词留 2 个位置——一口气预热几张卡时先到的短语会把 4 个位置全占了，后几张的单词只能排队等，所以低档只有不到 2 路在取时才能新开，高档随时能进。发音链查缓存时，预加载正在取就等它一会儿（最多 1.2 秒），快取好了直接放，不再重复取一条；等不到再在线取；正在取的就是等下要读的这一条也留着不删。缓存满了先清低档。连读预热从 4 张加到 6 张；测验“下一题”时再确认接下来 3 题的单词高档预加载；连读读短语前先确认一遍短语的高档预加载。发音链的音源顺序（有道所选口音 → 有道另一口音 → 百度 → 本地）、每路 2.5 秒熔断、单词/短语的读法、连读与测验的流程和判定一点没动；词数据、学习进度、存档格式不动。空间版不动（随后同步）。

## v1.51 — 2026-12-09

- **手动单张垫高只要刚好够用，不要多余空白（泰英 2026-12-09 11:29 在电脑上实测：v1.50 垫得太多了，滚到最底下下面一片空白，没必要；11:35 确认“对，就这样改”）。** 要求：只需要那张单张卡片的上方跟页面最顶端能够齐平就行；不要多余的垫高；每张卡要垫的高度都不一样；鼠标滚轮滑到最下面的时候，卡片上方就刚好齐平；长的卡不需要垫就不用垫，太短的卡垫长一点、稍微短一点的垫稍微长一点，就只需要刚好。原因：v1.50 的垫高块有个 100vh 的底（长卡也保持 100vh），滚到底卡顶会冲过页面顶端、下面留一整屏空白。现在手动单张的垫高块高度改成刚好够用的数——卡顶 + 一屏 - 页面高（不含垫高块的部分），不需要就是 0，不要 100vh 的底、不要 0.6×视口那种多余的量，顶多留 8px 取整余量；算法对当前垫高高度自洽，不管垫高块现在是 100vh 还是别的数，算出来都是刚好够用的数。点上一个/下一个还是只正常换卡，卡片位置一点不动、不自动滚动、不跳转；离开单张模式（切回双列、切页签）垫高块收回。顺序连读那套（v1.47 的钉顶 + 420ms 校验 + 0.6×视口加高）一点没动；双列、错题本、测验等其他逻辑一点没动。空间版不动。

## v1.50 — 2026-12-09

- **手动单张模式只被动垫高、不自动钉顶（泰英 2026-12-09 10:55 纠正：手动单张不要自动钉顶，点上一个/下一个只是正常换卡；要做的只是让用户自己手动往下滚时卡顶最高能够到页面最上方；10:57 再次确认：换卡时卡片位置一点都不要动，新卡就出现在原来那张卡所在的位置）。** 三（背诵闪卡）单张模式下，点“上一个/下一个”只正常换卡，不自动滚动、不跳到顶端、不移动，卡片保持正常位置和长度，跟原来一样；每次渲染当前卡后按连读那套算法算一下页面够不够长（卡顶 + 一屏 - 文档高），不够就把底部垫高块加高到够为止，用户自己往下滚时卡顶就能到页面最上方，够了就不用管，长卡本来就够长。垫高块在单张模式 + 闪卡页时一直留着，翻到哪张都可能要垫；切回双列、切页签就收回并恢复 100vh。不调 pinCardToTop、不跑钉后校验重钉。顺序连读、双列、错题本、测验等其他逻辑一点没动。空间版不动。

## v1.49 — 2026-12-09

- **点切换不再卡顿，对齐空间那种体感（泰英 2026-12-09 在 GitHub 上实测：点胶囊切视图/顺序打乱有点慢、稍微卡顿；空间那边双列和单张切换都没毛病）。** 根因是每次点切换都把全部卡片清空再一张一张全重建：切到双列要一次建几十上百张卡（每张有单词、音标、发音按钮、释义、短语按钮、拓展），同步阻塞主线程，点下去半天不出画面；空间是 React，切换只改变了的部分、复用已建好的卡片 DOM，所以一点就切过去。现在 GitHub 也一样：双列卡片按词 id 缓存复用（附状态签名——掌握/错次/盲测揭示/错题本样式，签名没变直接复用，变了只重建那一张；单张模式只建一张，不进缓存），切回来不再重建；第一次建（缓存没命中）也分批——先同步建好第一屏 12 张，剩下的每帧追加 12 张，点下去第一屏立刻出现；胶囊选中态本来就先变，点下去立刻有反馈。连读开始前先把剩下的分批一次刷完（连读循环按 id 找卡钉住，没建好的卡钉不到）。切换、打乱、连读的逻辑和结果一点没变，闪卡和错题本双列都按这套做。空间版不动。

## v1.48 — 2026-12-09

- **开关 UI 改成空间式胶囊分段（泰英 2026-12-09：GitHub 上顺序连读、两列视图、随机打乱、顺序练习是点了就切换的单个按钮；空间那边是胶囊里并排两个选项，像快/中/慢三档那样，点哪个就是哪个；空间那种是对的）。** 闪卡工具栏：视图切换改成胶囊 [🗂️ 两列视图 | 📇 单张卡片]，顺序/打乱改成胶囊 [🔢 顺序练习 | 🔀 随机打乱]；错题本工具栏同样改成胶囊（视图和顺序/打乱，照闪卡那套）。胶囊样式跟已有的快/中/慢、只读单词/单词+短语胶囊完全一样（灰底胶囊，选中那段白底深蓝字加阴影），深色模式也跟着走。点胶囊里哪段就切到哪种，点已选中的段也照常执行（点“随机打乱”那段每次都重新洗一次牌，跟空间一样）。播放按钮（▶️ 顺序连读本组 / ▶️ 连读全部错题）不动，还是单个开始/停止按钮——空间那边也是单个按钮，不是胶囊；错题本两个排序按钮（按错次 / 按字母）也不动，还是独立按钮——空间那边也是三个独立按钮。只改 UI 形态，切换、打乱、连读的逻辑一点没动。

## v1.47 — 2026-12-09

- **顺序连读切卡不再大幅弹跳，对齐空间版的弹法（泰英 2026-12-09 在电脑上实测：GitHub 上点顺序连读，切卡像从很高的地方弹上去，观感不好；空间那边就舒服）。** 根因是底部垫高块放错了位置：它放在 body 最顶部（顶栏前面），连读一显示就把整页内容往下顶 100vh，第一张卡被顶到 1500px 开外，平滑滚动要一路滑上去；而且垫高块越长、卡被顶得越下，补垫的算法越补越长（单张模式垫高块从 900px 一路长到 5464px、页面越撑越长），卡顶端永远贴不到顶，短卡更贴不到（最短的卡差 295px）。现在垫高块移到 `</main>` 末尾、只往下撑页面，不再顶内容；切卡改成空间同款 pinCardToTop（smooth + block:'start'，减弱动效时用 'auto'）；钉卡后 420ms 实测卡顶差值，页面已滚到底但卡顶还没贴上时，按“缺口 + 0.6×视口高”再加高、重新钉上去，每张卡最多 6 次——短卡缺口大、垫得就多，顶端照样能滑到和页面顶端齐平（桌面端优先保证，手机同样生效）。实测：单张和双列、桌面 1440×900 与手机 390×844，第一张卡都只滑 527px（原来 1532px），每张卡停稳后顶端都是 0（原来短卡差 68–295px），垫高块一直保持 100vh 不再疯长。卡片/模块进场还是只有透明度淡入，没有位移动画。空间版不动。

## v1.46 — 2026-12-09

- **11 项一起改，一个版本（泰英 2026-12-09 叫“开始改”“全部都要一起改”）。** ①发音加载更快：有道对 `agree on sth.`、`allow doing sth.` 这类短语返 500，预加载原来要等 8 秒才走下一档，现在 2.5 秒就切；同时最多 4 个预加载在飞，多的排队，点读时先把排队的预加载全停了、马上出声，划得快也不堵。②③短语里 one's 的 's 终于紧贴前面的词：弯撇 ’ 在部分手机字体里两侧留白大，短语按钮显示时统一转成直撇 '（只改显示，数据和朗读不动）；单词链接化也认弯撇了，`one’s` 不会被拆成 `one` + `’s` 两截。24 处（one's 直撇 9、one’s 弯撇 11、bachelor’s、child’s、It’s、sb.'s 各 1）逐个验过。④备份中心重开时粘贴框清空，不再留着上次的存档码。⑤顺序连读短卡顶不到顶：每次切到新卡后校验卡片顶部是不是真的贴到屏幕顶端，没贴到就把底部垫高块再加高（加到够为止），单张和双列视图、手机和电脑都生效；连读结束垫高块收回 100vh。⑥“只读单词”读完当前那组后上方弹“恭喜你背诵完本日的单词！”，每组只弹一次，连读进行中不弹。⑦测完点“查看报告”时上方弹“恭喜你完成本日测验！”。⑧顺序连读三档都再慢一点——慢的是词间停顿（一个词读完、下一个词出来前的间隔），不是发音本身变慢：快 450→700ms（单词+短语 650→900ms，词→短语 280→400ms），中 900→1300ms（1100→1500ms，400→550ms），慢 1500→2000ms（1700→2200ms，600→800ms）；卡片和语音还是同时出现。⑨反应力测验新题先只出英文单词，四个中文选项整一大块矩形蒙版模糊：电脑鼠标悬停显示，手机点一下显示；第一次点只显示、不会误选，显示出来后再点具体选项才是答题；下一题重新盖上模糊；计时器照常走。⑩题库/词库可多选：列表每行左侧加小方框，点行本身是单选（跟原来一样），点小方框是多选（比如 Day 1+2+3 错题合起来）；确认用灵动岛式小悬浮胶囊放屏幕底部居中，上面显示已选数量；列表底部加了垫高，滑到最底最后一项不会被胶囊挡住。⑪切页签不再串滚动：每个页签各自记住滚动位置，切回去落在自己原来的位置（没滑过就是顶部），跟空间一样；跳转到某模块时还是直接落到顶部。

## v1.45 — 2026-12-07

- **跳转收起顶栏瞬间到位、零过渡（跟空间一样，这次是真根因）。** v1.44 只去了入场动画 8px 的上滑，没去这处：顶栏 margin-top 和 transform 都带 0.3s 过渡，跳转收起顶栏时，新模块会被慢慢往上拉一个顶栏高度（约 330px），看着就是从下往上跳了一段——空间那边也是这个根因。现在跳转那次先挂 header-no-anim（transition:none），顶栏和内容瞬间到位，250ms 后摘除；点“展开菜单”时提前摘除，展开的滑动动画不受影响。手动收起/展开和滚动自动隐藏的滑动动画保留。

## v1.44 — 2026-12-07

- **模块切换不再从下往上滑一小段：只淡入。** 内容切换动画 fadeSlide 原来是从 translateY(8px) 滑到 0，跳模块时看着就是从下面往上跳了一小段（大跳修掉之后这段小上滑就显出来了）。现在只淡入（opacity 0→1），不带上滑，跳过去目标模块直接稳稳出现在顶部。

## v1.43 — 2026-12-07

- **模块跳转不再从最底下往上滑：直接落在目标模块顶部。** 之前跳过去是平滑滚到顶（window.scrollTo({top: 0, behavior: "smooth"})），二里滑得深时要从最底下一路滑到最上面（跟空间原来一样的问题）。现在 jumpToTab 里切页签后立刻回到顶（window.scrollTo(0, 0)，不带平滑滚动），第一帧就稳稳落在目标顶部，只剩面板本身的淡入，跟空间一致。原来三处单独的平滑 scrollTo（背诵、测验、测验本日错题）删掉了，统一走 jumpToTab。测验里点“下一题”滚回卡片顶、顺序连读钉卡片的平滑滚动不动（那是模块内短距离滚动）。

## v1.42 — 2026-12-07

- **深色模式全面重做：按 Via 浏览器深色模式的做法（亮度反转、色相保留、对比度够），把页面里全部 118 个颜色工具类都过一遍。** v1.41 只改了蓝和琥珀，红/灰/绿等还看不见。这次：深色字一律换浅色（深蓝字→浅蓝 #93c5fd，深红字→浅红 #fda4af，对比度 7.74，深绿字→浅绿 #6ee7b7，对比度 9.60，深琥珀字→浅琥珀 #fcd34d，对比度 10.15，近黑字 slate-950 / #1e293b→#e2e8f0，对比度 11.87，灰字 slate-400/500/600→#cbd5e1，对比度 9.85）；浅色底一律换深 tint（包括半透明的 /50 /60 /70 /80 /90 浅底，都换成对应深 tint 半透明）；深蓝按钮提亮（#1e3a8a→亮蓝 #2563eb，白字对比度 5.17；blue-900→#1e40af）；浅色边框换深色。绿/红按钮保持原色（白字对比度本来就够，提亮反而会让白字看不清）。

## v1.41 — 2026-12-07

- **深色模式重做：按人眼在深色下的视觉效果重新设计。** v1.40 只改了一部分，效果还不如手机浏览器自带的深色模式：深蓝字（#1e3a8a）在深色底上对比度只有 1.41、基本看不清，浅色卡片（bg-amber-100 / bg-blue-100 等）还是亮的、刺眼。这次全部改掉：深蓝字换成浅蓝（#93c5fd，对比度 8.11），深蓝按钮提亮成亮蓝（#2563eb，白字对比度 5.17），深蓝边框换成浅蓝（#60a5fa）；浅色琥珀/蓝/绿/红底都换成深 tint，上面深琥珀字/深绿字也换成浅琥珀/浅绿；浅色边框和浅色悬停底也都换深色。上面这些组合的对比度都验过（正文 14.48、标题 13.35、次要文字 9.85，都过 4.5）。

## v1.40 — 2026-12-07

- **深色模式：跟随系统，电脑和手机都生效；顶栏可手动切换。** 原来页面完全没有深色适配，手机上看着是深色是因为手机浏览器自己把页面强制变暗了，电脑浏览器默认不这么做，所以电脑上还是亮的。现在页面自己支持深色：系统开了深色就自动变深（电脑和手机都一样），顶栏多了个“🌙 深色 / ☀️ 浅色”按钮，点了就手动切换、记在本地，下次打开还记得；系统深色偏好变了、且没手动选过，就跟着变。深色下底色、卡片、文字、边框、输入框都换成深色，彩色按钮和徽章不动；选择存在本地，不进学习进度存档。

## v1.39 — 2026-12-07

- **顺序连读时当前卡片顶端钉在屏幕顶端（像测验那样），卡片不动。** 点“顺序连读”就自动跳成这样、一直保持。页面有时不够长、卡片顶不到顶端的问题也修了：连读时在页面底部垫高一块（100vh），页面就够长了，卡片顶端能顶到屏幕顶端；连读结束就收起垫高块。用户手动滚动（鼠标滚轮上下滚、手机屏幕上下滑）就松开钉住，方便他滚去点切换快慢之类；点了切换快慢（快/中/慢）之后，又重新把当前卡片顶端钉回屏幕顶端。

## v1.38 — 2026-12-07

- **修了顺序连读“暂停后再点继续就继续不了”的问题。** 原因：点“暂停”时会把当前正在读的语音停掉，但读语音的等待（speakText）只在语音自然放完时才结束，停掉它不会触发结束，于是连读就永远卡在当前这个词上，点“继续”也接不上。现在停掉语音时会先把这个等待放行，循环走到暂停等待处，点“继续”就能接上后面。顺带也修了同类问题：连读中途点“停止”时如果正好在读词，也不会卡住。实测验证：没有这个修法时，读到第 2 个词中途暂停再继续会一直卡住；有了这个修法，暂停再继续能读完。

## v1.37 — 2026-12-07

- **顶栏收起时，有效内容贴到页面最顶端，上面不再留空。** 原来顶栏收起（跳转收起或手动收起）只是把顶栏平移出屏幕，它在页面里占的位置还在，内容下面留了一大截空。现在收起时主内容区也上移一个顶栏高度、贴到页面最顶端，跟顶栏一起滑动；点“展开菜单”时顶栏滑下来、再把内容顶下去。只在手动收起/跳转收起时这样做，上下滑动自动隐藏顶栏时不这样做（那时页面已经滚下去了，上面没有空隙可补）。窗口大小变了（顶栏换行高度变了）会重新贴顶。

## v1.36 — 2026-12-07

- **顺序连读时提前预加载后续单词的语音，卡片弹出来语音就同步出来。** 原来连读只预热了当前和下一张卡，读到后面的词时语音要现取，卡片弹出来还要等一会儿才出声（网慢时更明显），慢速下这等待感更重。现在连读开始先预热前 4 个卡片的语音，读到第 i 个时把第 i+4 个的语音也预热上、一直保持 4 个领先，当前词读着、停顿着，后面的语音就在后台取好了。慢速只加长词间停顿，单词发音一直是正常语速，卡片一弹出来语音就同步读出来。

## v1.35 — 2026-12-07

- **页面里点按钮跳转到另一个模块时，直接收起顶栏。** 比如打卡计划里点“背诵本日单词”跳到闪卡、点“测验本日单词”跳到测验、错题本里点“错题本反应测验”跳到测验、测验结束点“去错题本看看”、首页点“打开26天打卡计划”或“直接进入发音闪卡”，跳转后顶栏直接收起来（跟点了“收起顶栏”一样），之后上下滑动也不再把顶栏带出来，只有点了“展开菜单”它才会回来。自己点顶栏的页签切换（比如从一选到三、选到四）不走这条：没点收起顶栏时保留上下滑动显示/隐藏，点了收起顶栏后还是只有点“展开菜单”才回来。

## v1.34 — 2026-12-07

- **点了“下一题”滚回时，顶栏不再滑下来。** 原来点了下一题、页面往上滚的时候，顶栏（顶部菜单）会跟着滑下来盖住卡片顶端。现在滚回期间先拦住“上滑就显示顶栏”那条分支，顶栏如果已经收起来了就保持收起，滚完 700ms 后恢复正常；滚到离顶端 40px 以内仍正常显示顶栏。不管之前页面滚到多下还是多上，点了下一题就对齐到那个位置。
- **电脑上“下一题”也改成横着的小胶囊。** 原来电脑上是单词右边一个竖条“下一题 ➡️”，现在电脑和手机都用同一个悬浮胶囊（灵动岛/原子岛样式），居中浮在屏幕底部上方；横着的“下一题”箭头 ➡️ 保留。竖条已去掉。

## v1.33 — 2026-12-07

- **点了“下一题”后，新题目卡片顶端平滑滚回屏幕最顶端。** 原来点了下一题，新题目出来了，但屏幕还停在上一题反馈那里（滚下去看考点解析的位置），新题目的单词可能在屏幕上面、看不到，得自己往回滚。现在点了下一题，卡片顶端就对齐屏幕最顶端、平滑滚回去，直接安心作答。电脑和手机都一样。

## v1.32 — 2026-12-07

- **手机上测验“下一题”改成悬浮胶囊（灵动岛/原子岛样式）。** 原来是一条通栏长方框贴着屏幕底边，太难看了。现在改成居中悬浮的圆角胶囊：圆角、浮在屏幕底部上方、两边留空，像苹果灵动岛那样；还是 body 直属子级，fixed 不受面板动画影响，答完题钉在屏幕底部、滚动不动；新题目、测验结束、切到别的页面时自动藏起来。电脑上竖条下一题没动。

## v1.31 — 2026-12-07

- **修了手机上“下一题”固定条钉在页面底部的 bug。** v1.30 把固定条放在反馈里面，结果它被测验卡片所在的面板动画（`panel-animate`，动画结束还留着 `transform`）拽住了，`fixed` 不再相对屏幕，而是相对面板，所以按钮跑到页面最底下、滚走了，屏幕上点不到。现在把固定条挪到 `body` 的直属子级（跟顺序连读悬浮条、提示框一个位置），不再受面板动画影响，答完题它就钉在屏幕底部，一直看得见、点得到。新题目、测验结束、切到别的页面时它会自动藏起来。电脑上竖条下一题没动。

## v1.30 — 2026-12-07

- **测验的“下一题”不用再滚到底下去点了。** 原来“下一题”在反馈的最底下，考点解析一长就把它顶出屏幕，手机上基本每次都要滚一下才能点到。现在分两边处理：
  - **电脑宽屏：** “下一题”做成一条竖着的按钮（跟打卡计划里竖着的“测验本日错题”一个样式），贴在单词的右边、靠近卡片外侧，答完题才出现；最后一题竖条改成“成绩”，点一下看本轮成绩报告。
  - **手机窄屏：** “下一题”固定在屏幕底部（像顺序连读的悬浮条），答完就一直在底下看得见，不用滚；反馈下面留了空，固定条不会盖住反馈内容。
  - 答题、计分、错题本、反馈内容都没动；竖条和固定条都是点一下进下一题，跟原来同一个动作。

## v1.29 — 2026-12-07

- **顺序连读加了快/中/慢三档速度，默认中速。** 原来读完一个词只停 0.45 秒（只读单词）或 0.65 秒（单词+短语）就读下一个，刚听完一个词、下一个就来了，基本没时间想意思。现在发音闪卡和顽固生词本的连读工具栏里都加了一个“速度：快/中/慢”开关，两处同步，选了就记住（跟着存档走，换设备导入备份也在）：
  - **快：** 原来的速度（词间停 0.45 秒/0.65 秒，词和短语之间停 0.28 秒）。
  - **中（默认）：** 词间停约 1 秒（只读单词 0.9 秒，单词+短语 1.1 秒），词和短语之间停 0.4 秒。
  - **慢：** 词间停约 1.5 秒（只读单词 1.5 秒，单词+短语 1.7 秒），词和短语之间停 0.6 秒。
  - 只改了词与词之间的停顿，单词本身的发音速度没变；暂停/停止、单张卡片跟读、打乱顺序都没动。
- **慢速跟读真的变慢了。** 原来“🐢 慢速跟读”和“🐢 慢速精听”的慢速只把语速放到 0.72 倍，短单词只差零点几秒，听着跟正常速度差不多。现在慢速放到 0.55 倍（手机自带语音是 0.5 倍），明显慢下来了，跟正常速度一听就能分出来。
- **存档兼容。** 词条还是 813 条、26 天；速度档是新加的可选项，旧版备份里没有这一项，导入时默认中速，进度保留；其他功能都没动。

## v1.28 — 2026-12-07

- **修了拓展里点开弹错词的问题。** 发音闪卡和顽固生词本里，点拓展与考点里的词会弹一张单词卡片；有 7 个词点开弹的不是点的那个词，而是去掉词尾后的原形——比如点 analyses 弹出来的是 analyse，点 contents 弹出来的是 content。原因是这些词的屈折形式（复数、过去式）没有单独的条目，查词时按词干去掉了词尾、落到了原形上。这次把缺的 6 个形式补进了词库，点开就弹对的卡片了：
  - A-29b analysis → analyses（复数，[əˈnæləsiːz]）
  - C-56 content → contents（复数，[ˈkɒntents]）
  - F-1 facility → facilities（复数，[fəˈsɪlətiz]）
  - F-21 found → founded（过去式/过去分词，[ˈfaʊndɪd]）
  - L-6b lie → lied（过去式/过去分词，[laɪd]）
  - S-25 spoil → spoiled（过去式/过去分词，[spɔɪld]）
- **纯粹错误的词形不再可点。** A-20b advice 的拓展里举的错例 advices（“不能说 advices”）原来点开会弹 advice；advices 本来就不是真词，没有正确的卡片可弹。现在可点词只认精确匹配，靠词形还原才对上的不再生成按钮，advices 变回了纯文本，点了什么都不打开。测验反馈里的考点解析没动（它点开是直接读发音，读的是显示的那个词本身，不会读错词）。
- **排查方法。** 用页面上那套真实的查词代码，对全部 813 条的拓展逐个按钮比对了一遍（显示的词 vs 弹出来的词），原来 11 个错按钮（7 个不同词），现在 0 个；短语弹窗本来就没错。这次排查的脚本和方法记在词库的排查报告里，下次加词时可以再跑一遍。
- **存档兼容。** 词条还是 813 条、26 天；只加了 6 条 related_words、改了一个查词规则，旧版备份照样能导入，进度保留；其他功能都没动。

## v1.27 — 2026-12-06

- **连读按当前显示的顺序读；错题本加了随机打乱。** 原来连读（“顺序连读本组”/“连读全部错题”）总按原来的顺序读：闪卡点了“🔀 随机打乱”再点连读，还是按原来顺序一个一个读；错题本更是连打乱的按钮都没有，只有错次从高到低和字母 A→Z 两种顺序。现在连读读的就是屏幕上卡片的顺序：
  - **闪卡两种顺序：** 原来顺序、打乱后顺序。打乱开了，连读就按洗牌后的顺序读；没开，就按原来的顺序读。显示顺序和连读顺序是同一份，不会读一个、显示另一个。
  - **错题本三种顺序：** 错次从高到低、字母 A→Z、随机打乱后按顺序读。错次和字母按钮旁边加了一个“🔀 随机打乱”按钮（跟闪卡同一套做法，点了变“🔢 顺序练习”）；打乱开了，卡片显示和连读都按洗牌后的顺序，关了就回到当前排序。换排序或换子栏（主栏/已攻克栏）时，打乱会自动关掉、回到第一张，跟闪卡换组时的做法一样。
  - 单张卡片模式还是 v1.26 那样，读到哪个词卡就切到哪个词，一张一张跟着走，不乱跳。
- **存档兼容。** 词条还是 813 条、26 天；旧版备份照样能导入，进度保留；其他功能都没动。

## v1.26 — 2026-12-06

- **单张卡片模式下，顺序连读读到哪个词，卡就切到哪个词。** 原来发音闪卡背诵和顽固生词本里，用两列视图点“顺序连读本组”/“连读全部错题”，读到哪个词就会跳到当时那个词的卡片方框上；但用单张卡片模式时，卡片不会自己切换，读的词变了、显示的卡还是原来那张。现在单张模式也一样了：每读到一个词，就把单张卡切到正在读的那个词、再加上正在读的高亮；悬浮控制条（进度、单词、短语、暂停）一个字没动。两列模式还是原来的高亮+滚动，没动；连读顺序、只读单词/单词+短语两种模式、暂停/停止、每词之间的停顿也都没动。
- **存档兼容。** 词条还是 813 条、26 天；旧版备份照样能导入，进度保留；其他功能都没动。

## v1.25 — 2026-12-06

- **底层语音预加载优化：凡是有语音的地方，卡片一加载就提前把语音准备好，点了就能直接听到真人发音。** 顺序都是当前优先、再往后：先加载当前显示的卡片/第一题，再加载后面的；走的还是原来的发音链（有道真人所选口音 → 有道另一口音 → 百度翻译合成语音 → 设备自带语音），预加载只取音频、不自动播。
  - **反应力测验：** 一轮建好（题目列表定下来）时就把本轮题目的单词语音提前预加载——先第一题、再按顺序往后取。原来选了词库（比如“全部高频词库，随机抽十题”）再点“▶️ 开始测验”，第一题的发音是现取现读，要等网络，所以出来得慢。一轮的词本来就是选词库时（下拉框一换、或切到测验页）就选好的，不是等点了开始才选，所以选完词库、还没点开始之前，第一题的语音就已经在后台取好了。所有词库都覆盖（全部、顽固生词本、高频易错词、每日错题、指定每日任务），报告页“再测本轮错题”那条路也一样，因为预加载跟的是建好的本轮题目；顺序仍是打乱的。开始前的模糊门、计时、出题自动读音的开关都没动。
  - **顽固生词本（错题本）：** 原来没有预加载，现在补上了，跟闪卡同一套做法——单张模式预加载当前一张和下一张，两列模式只预加载当前看得见的卡（滚动进来再取）；预加载的内容跟闪卡一样是单词 + 短语各分段。
  - **单词卡片弹窗（从闪卡/错题本的拓展点开的那个）：** 卡片一弹出来就立即预加载卡片上那个词/短语的语音，点了卡片里的 🔊 马上就有声。
  - **闪卡：** v1.13 的预加载已经是完整的（单张当前+下一张、两列只加载看得见的），这次核实过没动。**测验反馈：** v1.21 的预加载（反馈出现时预加载短语分段和考点解析里能点的词/短语）也在，这次没动。
- **存档兼容。** 词条还是 813 条、26 天；旧版备份照样能导入，进度保留；其他功能都没动。

## v1.24 — 2026-12-06

- **日卡上“测验本日错题”跳过去后，词库终于选成当天的错题了。** v1.23 没修对：点 Day 4 的“测验本日错题”（1 个词），跳过去还是“全部高频词库，随机抽十题”，有进行中的测验时还停在旧题上，重新加载后测验区直接是空的。真原因是“每日错题”那个分组重建时，有一句代码去读 `<optgroup>` 的 `.options`——真浏览器里 `<optgroup>` 根本没有这个属性，一读就报错；报错的位置正好在下拉框被重置回 ALL 之后、开新一轮之前，所以词库回落到 ALL、也不开新轮。现在改成读下拉框自己的选项集合来查（下拉框的 `.options` 是合法的，也包含分组里的选项），闪卡那边同样的毛病也一起改了。那天没有错题时还是给个提示，不开空测验；“测验本日单词”那条路没问题，没动。
- **存档兼容。** 词条还是 813 条、26 天；旧版备份照样能导入，进度保留；其他功能都没动。

## v1.23 — 2026-12-06

- **日卡上“测验本日错题”跳过去后，词库一定选成当天的错题了。** 原来点某天的“测验本日错题”，跳到反应力测验后词库没选上，退回了全词库随机抽 10 题。原因是点按钮时先给下拉框赋值、再切页，而“每日错题”那个分组是切页时才重建的——赋值那一刻那天的选项还不存在，下拉框就把赋值静默吞掉了。现在点按钮时先把“每日错题”分组重建一遍（那天的选项一定在），再赋值、再切页，下拉框里选中的就是那天的错题，题库就是那天错题本里的词，有几个测几个。切页时没题目会自动开一轮，之前还会再开一轮，现在只开一轮，不重复了。那天没有错题时还是给个提示，不开空测验。顺便查了“测验本日单词”那条路（指定每日任务），它的分组只在打开页面时填一次、切页时不重建，没有这个问题，没动。
- **存档兼容。** 词条还是 813 条、26 天；旧版备份照样能导入，进度保留；其他功能都没动。

## v1.22 — 2026-12-06

- **“生成并复制存档码”不再往导入文本框里贴码了。** 原来点一下按钮，生成的码会同时贴进下面那个用来粘贴导入码的文本框里（还会触发预览），这是不对的。现在点按钮优先用剪贴板接口直接复制到剪贴板，文本框不动、也不重新预览，提示还是“一键存档码已生成并复制到剪贴板！”；只有剪贴板写入失败（比如浏览器不给权限）时才走原来的兜底：把码放进文本框、选中，提示“存档码已生成在下方文本框，请全选复制”。文本框的提示文字也改了，不再提“点击上方生成按钮”，只说粘贴导入的事。
- **存档兼容。** 词条还是 813 条、26 天；旧版备份照样能导入，进度保留；导入的路子（粘贴码 → 预览 → 导入）、JSON 文件导出、存档码格式都没动。

## v1.21 — 2026-12-06

- **反应力测验反馈里的“💡 考点解析”能点读了。** 里面的单词、短语变成可点按钮（虚线下划线，跟闪卡的拓展一样能看出来可点），点了直接读发音、不弹任何界面（跟背诵闪卡不一样：闪卡点拓展词会弹单词卡片，测验反馈里不弹、不显示详细意思）。
- **反馈出现时，语音都提前在后台取好。** 反馈一出现就把反馈里能点的都预加载（目标词、高频短语各分段、考点解析里能点读的词/短语）。走的还是原来的发音链（有道真人所选口音 → 有道另一口音 → 百度翻译合成语音 → 设备自带语音），预加载只取音频、不自动播，点了马上就有声。
- **存档兼容。** 词条还是 813 条、26 天；旧版备份照样能导入，进度保留；其他功能都没动。

## v1.20 — 2026-12-06

- **26天打卡计划每张日卡上加了一个“测验本日错题”竖按钮。** 位置在早/中/晚三行任务的右侧、“测验本日单词”按钮的正上方，竖排、高窄；每张卡上一直显示，按钮下方标当天错题数（有错题显示几词、没有显示“暂无”）。点了只测那天错题本里的词（跟测验题库下拉里“每日错题”那天的词库一样）；那天没有错题时给个提示，不开空测验。现有的背诵/测验本日单词两个按钮、三行打勾任务、卡片其他内容不动；错题本一变按钮上的词数跟着变。
- **存档兼容。** 词条还是 813 条、26 天；旧版备份照样能导入，进度保留；其他功能都没动。

## v1.19 — 2026-12-06

- **测验题库下拉里“指定每日任务”打不开修好了。** v1.17 把“每日错题”挪到前面之后，填每天任务的代码是按“下拉框里的第一个分组”找位置的，第一个分组变成了每日错题，26 个选项就被填错地方、随后又被每日错题的清空清掉，指定每日任务分组一直是空的、点不开。现在给指定每日任务分组加了 id，按 id 找来填，不再按位置找；每日错题分组本来就是按 id 找的，不用改。
- **发音闪卡背诵的下拉也加了“每日错题”词库选择。** 顺序是：全部 → 仅看尚未掌握 → 仅看已掌握 → 每日错题 → 按 26 天打卡计划筛选；只列错题本里有词的天、选项上标词数；选了某一天，闪卡只显示那天错题本里的词；错题本一变、切到闪卡页时列表跟着刷新，没有错题的天不显示。填闪卡每天任务的代码也改成按 id 找分组，不然加了每日错题分组后会出同样的 bug。
- **存档兼容。** 词条还是 813 条、26 天；旧版备份照样能导入，进度保留；其他功能都没动。

## v1.18 — 2026-12-06

- **26天打卡计划里，每天三项任务改成一样的短写法。** 每天卡片上的早/中/晚三项打勾任务原来各写各的（早“网课前闪卡听读混眼熟”、中“看专升本网课圈画考纲短语”、晚“完成本日反应力测验与纠错”），现在三项都改成“读一遍，测一遍”——每天干的事都是一样的，都是读一遍、测一遍，不是早上只读、中午只测这样分开的；“看网课”那句去掉了。早/中/晚三个打勾项保留，打勾、划线、已通关状态都没动；每天卡片上的标题、复习滚动、核心高频点、背诵/测验按钮不动；模块 1 的背词法说明不动。
- **存档兼容。** 词条还是 813 条、26 天；旧版备份照样能导入，进度保留；其他功能都没动。

## v1.17 — 2026-12-06

- **测验题库下拉里，“每日错题”挪到“指定每日任务”前面。** 下拉顺序现在是：全部 → 顽固生词本 → 高频易错词 → 每日错题 → 指定每日任务。每日错题的标签还是“📕 每日错题 (Day 1 ~ Day 26)”，只显示有错题的天、没有的暂时不显示、有了再加上去，这个行为没变；选了某一天还是只测那天的错题。
- **存档兼容。** 词条还是 813 条、26 天；旧版备份照样能导入，进度保留；其他功能都没动。

## v1.16 — 2026-12-06

- **报告页加了“再测本轮错题”按钮。** 反应力测验结束后的报告页上，本轮有答错的就多一个按钮“🔁 再测本轮错题 (N)”（N 是本轮错的词数），点了只测本轮错的词，有几个测几个；本轮全对时这个按钮不出现。原来的“🔄 再测一轮”和“📕 去顽固生词本攻克错题”两个按钮不动。
- **测验题库下拉里加了“每日错题”列表。** 在“📅 指定每日任务 (Day 1 ~ Day 26)”下面再开一个列表“📕 每日错题 (Day 1 ~ Day 26)”，只列错题本里有词的天，选项上标出词数（如“Day 1 · 错 5 词”）；没有错题的天不显示，等有了错题再出现。选了某一天，题库就是那天错题本里的词，有几个测几个，不足 10 题不补别的词。错题本一变这个列表就跟着变，某天清零就从列表里消失。原有的全部词库、顽固生词本、高频易错词、指定每日任务都不动；错题本页那个“🎯 错题本反应测验”还是测全部错题。
- **存档兼容。** 词条还是 813 条、26 天；旧版备份照样能导入，进度保留；盲测、字号、只第一题模糊、超时规则、短语分段读、预加载、发音链、聪明随机、序号模糊、错次累计、错题本分栏都没动。

## v1.15 — 2026-12-06

- **测验里单词的序号答完才显示。** 反应力测验答题时，单词上方那个序号（如 [字母A · 15]）答题前是模糊的、看不清字，选完答案后才清楚显示；每道新题重新模糊。“📕 错题本词 · 已错N次”那个徽章不动。第一题开始前整题模糊的规则不变。
- **聪明随机再改进，字形相近的词优先放在一起。** 测验选项现在优先选：同天且字形相近 → 同天其他词 → 全库字形相近 → related_words/同首字母同词性 → 同词性 → 全库。字形相近指编辑距离小、或共享较长子串、或首字母相同且大半字母相同、或共用同一套字母（如 abroad / board / aboard / broad 这组，现在会优先一起出现）。意思完全相同的词绝不同时出现（如 accomplish / achieve 意思完全一样）；意思相近的可以一起出现（如 advice 忠告·名词 / advise 劝告·动词）。每轮重新随机不变。
- **存档兼容。** 词条还是 813 条、26 天；旧版备份照样能导入，进度保留；盲测、字号、只第一题模糊、超时规则、短语分段读、预加载、发音链都没动。

## v1.14 — 2026-12-06

- **发音链加了百度翻译语音。** 发音顺序改成：有道所选口音 → 有道另一口音 → 百度翻译语音 → 本地机器声。百度是国内接口，不用 key 就能出音频；它是神经网络合成音，不是录好的真人声，但比手机自带的好得多。有道真人声优先，短语只要有真人声就尽量用真人声。预加载同样按这条链走，点了直接放最好的一路；顶栏状态标记如实显示最终出声的是哪一路（有道美音/英音、百度、本地降级）。
- **v1.13 的注意作废。** 上个版本说“有道三个口音都没有音频的短语点了还是本地机器声”，从这个版本起这类短语改走百度（实测 pay attention to something、leave a good impression on somebody 都能出声），不再直接掉到本地机器声。
- **advise 拓展里点“advised”弹错词修好了。** 词库给 advised 补了一条（音标 [ədˈvaɪzd]、过去分词，意思“被建议（用于 It is advised that… 结构）”），点“advised”直接显示 advised 本身，读 /ədˈvaɪzd/，不再指到 advice 上；related_words 从 696 条变成 697 条。
- **accuse 短语栏一处笔误改过来了。** “accuse sb. of sh.”改成“accuse sb. of sth.”，分段、短语索引、预加载都按改后的走；读音本来就是对的（清洗时 sh. 也会展开成 something）。
- **存档兼容。** 词条还是 813 条、26 天；预加载缓存只存在内存里，不进存档、不改存档结构；旧版备份照样能导入，进度保留；盲测、字号、聪明随机、只第一题模糊、超时规则都没动。

## v1.13 — 2026-12-06

- **短语音频预加载。** 到一张闪卡上，后台就把这张卡的单词和全部短语段的有道音频取好，点了直接放，不用再等 2.5 秒；单张模式同时预加载下一张卡，两列模式只预加载当前看得见的卡。预加载失败的记下来，点了直接走下一步，不用干等。顺序读（朗读短语/慢速精听）同样用预加载好的音频。
- **所选口音没有音频时，试另一口音的真人声。** 有道对个别短语（如 look forward to seeing you）美音返回 500、英音有音频，现在出错时先试另一口音，实在没有才降级成本地机器声；2.5 秒超时不重试（网慢时不要多等）。顶栏的状态标记如实显示最终出声的是哪一路。
- **注意：** 有道对个别短语三个口音都没有音频（如 pay attention to something、leave a good impression on somebody，实测三个口音都返回 500），这类短语预加载也变不出真人声，点了还是本地机器声——只是会立刻出声，不用等。
- **闪卡默认单张卡片。** 发音闪卡背诵点进去默认就是单张卡片模式（原来默认两列视图）；顶上的两列/单张切换按钮留着，想换再点。错题本的默认不动（还是两列）。
- **存档兼容。** 预加载缓存只存在内存里，不进存档、不改存档结构；旧版备份照样能导入，进度保留；盲测、字号、聪明随机、只第一题模糊、超时规则都没动。

## v1.12 — 2026-12-06

- **累计错次一直算。** 标为掌握、移出错题本之后，错次不再清零；之后再答错，从原来的次数上继续加。错 3 次、标掌握、再错一次，显示累计错 4 次。测验反馈、错题本卡片、统计里的“累计错 N 次”都以同一个次数为准。
- **错题本分了两个子栏。** “📕 错题本”是现在还在错题本里的词；“✅ 已掌握”是错过、现在已标记掌握的词。两栏里每个词都清楚显示自己的累计错次，顶部三块统计数字按栏区分，各显示当前栏自己的词数和累计错次。已掌握栏里的词再答错（测验答错或闪卡标“有点模糊”），错次加 1、自动回到错题本主栏。单张模式在当前子栏内翻页。
- **注意：** 这个版本之前标掌握的词，错次已经被旧代码清掉了，恢复不回来，所以不会出现在“已掌握”栏里，这是旧行为留下的、不是 bug。
- **存档兼容。** 没改存档结构、没加新字段（两栏都由现有的已掌握标记和累计错次推出）；旧版备份照样能导入、合并照旧（错次合并取大值）；盲测、字号、聪明随机、只第一题模糊、超时规则都没动。

## v1.11 — 2026-12-05

- **测验反馈里的短语也按段读。** 答完题后反馈区那行“⭐ 高频短语”不再整行一点读整句，改成和闪卡短语栏一样：每段短语单独标出来、可点只读那一段；旁边加了“🔊 读全部短语”按钮，按顺序把全部段读一遍、段间停约 700ms，点单条或再点按钮可打断。“💡 考点解析”那行不动，还是纯文本。
- **错题本加了单张切换。** 顽固生词本原来只有两列网格，现在照闪卡那样加了视图切换：两列网格 ↔ 单张卡片；单张模式下卡片内部顶部有“上一个 / 下一个”，一次只看一张。默认还是两列网格；排序变化回到第一张，移出单词后序号夹在有效范围内；不加随机打乱（错题本按错次/字母排）；盲测仍不走错题本。
- **存档兼容。** 旧版备份照样能导入，进度保留；盲测、字号、聪明随机、只第一题模糊、超时规则都没动。

## v1.10 — 2026-12-05

- **短语栏按段点读。** 短语栏按“；”分段，每段单独可点、只读那一段的英文，不再整行一点读整句；括号里的替换说法（如 by chance）也单独成段、可点可读；“=”链、“/”并列、逗号并列拆成多条共用同一个意思；“裸中文”续段（如“上台”）挂到上一段当第二释义。提示改成“👆 点一条，读一条”。
- **“朗读短语”和“慢速精听”顺序读完。** 两个按钮按顺序把全部短语读一遍，段与段之间停约 700ms，慢速的按慢速读；点单条短语或再点按钮会立刻打断正在读的序列。
- **拓展与考点里的短语可以点开。** 按最长匹配，点开弹卡片，显示短语、“短语”、中文意思，还能听发音（走现有短语清洗，sb./sth. 展开再读，不读音标）；短语索引来自全部词条短语栏分段后的短语（含括号里的）加上 related_words 里 53 条短语。单个单词弹窗不变。
- **词库数据同步。** related_words 补了 53 条短语（如 put up with、call off、lay emphasis on sth.、motor car），4 条短语栏清掉粘贴残留（Q-2b、I-23b、S-35、R-39）；词条还是 813 条、26 天不变。
- **测验答完反馈里的“⭐ 高频短语”那行没改。** 它和闪卡短语栏不是同一段渲染逻辑（是测验答题处理里单独写的整行点读），保持原样。
- **存档兼容。** 旧版备份照样能导入，进度保留；盲测、字号、聪明随机、只第一题模糊、超时规则都没动。

## v1.9 — 2026-12-05

- **README 的旧说法改过来了。** 数据说明里的“词条实测为 529 条”改成 813 条（529 条 PDF 编号词加 284 条 PDF 相关词）；打卡计划“覆盖 A 至 W-Z”改成“A 至 W”，和实际词表对上。

## v1.8 — 2026-12-05

- **README 里的 24 天改成 26 天。** 仓库说明标题（中英文）、简介、打卡计划和用法里的“24 天”都改成“26 天”，和 v1.4 改成 26 天的打卡计划对上；页面标题在 v1.4 时就已经是 26 天了，不用改。

## v1.7 — 2026-12-05

- **盲测改成按整张卡片、点开一直显示。** 点卡片里任意一处中文，整张卡片的中文（释义、短语、拓展）一起显示；点“已掌握”、切顺序/随机这些操作之后也不会变回模糊，只有手动关掉盲测或刷新页面才重置；再点已显示的中文不会重新遮回去。电脑上鼠标悬停不再显示，只能点击。
- **点短语只出声、没有动态效果了。** 点短语那行还是整句朗读，但不再有脉冲动画；“朗读短语”和“慢速精听”两个按钮各大了一档，慢速精听仍比朗读短语小一档。
- **电脑上字放大了一档，手机上不动。** 单词最大，中文释义第二、比单词小一点，短语、拓展、按钮只保证看得清楚；卡片间距收紧了一点，单张卡片模式在电脑上一屏内放得下（小屏要把顶栏收起来）。

## v1.6 — 2026-12-05

- **拓展里的 B 词也能点开听发音、看意思。** 拓展与考点里提到、但没收进词表的词（如 plentiful、proper、suitable、foreign、obvious、huge），现在点开弹出卡片，显示音标、词性、中文释义，还能听发音；共补了 26 个。词表还是 813 条，不变。
- **盲测也遮拓展里的中文。** 遮中文盲测原来只遮单词释义和短语里的中文，现在拓展与考点里的中文也遮住，点中文才显示；“拓展与考点：”这个小标题不遮。测验答完后的解析回顾不在盲测场景里，不遮。

## v1.5 — 2026-12-05

- **短语那行文字本身可以点开听整句。** 单词卡片里浅黄色短语框，点短语那行文字就整句朗读短语（正常语速，只读清洗后的纯英文）；短语里的单词点开仍只弹单词卡片，不会同时触发整句朗读；盲测模式下点中文只显示释义。原来的“朗读短语”“慢速精听”两个按钮保留。

## v1.4 — 2026-12-05

- **词库扩到 813 条、打卡计划改成 26 天。** 按 PDF《统招专升本高频词汇》把原来只在派生文字里的相关词也收成独立词条（原 529 条编号词头不动，只改天数；新增 284 条，如 abroad、board、broad、actress），每天约 30 个词，26 天学完。页面标题、打卡计数、导出都跟着改成 26 天。
- **短语 / 派生词 / 拓展考点里的单词可以点开。** 点一下弹出卡片，显示单词、音标、词性、中文释义，还能听发音；查不到的词不设点击。短语里的词按全局词表查找，加了轻量词形还原。
- **反应力测验干扰项改成聪明随机。** 优先抽同一天、同词性、形近义近的词，每轮重新随机；中文释义和正确答案撞车的词不再当干扰项。
- **发音准确。** 朗读只送英文原文，音标绝不会被当成英文读；短语清洗加了兜底，去掉音标段和 IPA 字符。修了 actor 短语栏里混进 actress 音标的老毛病（actress 已独立成条）；还修了短语清洗器会把 spare、share、speaking 读坏的毛病（sb./sth. 缩写展开时误伤了以 sh/sp 开头的完整单词）。
- **发音闪卡三处改动。** 遮中文盲测现在连短语里的中文也遮住；顺序连读“单词+短语”模式同时显示单词和短语，悬浮条显示区放大；单张卡片加了顺序/随机打乱切换，随时来回切，每天第一次打开默认按顺序。
- **存档兼容。** v1.0 / v1.2 / v1.3 的 JSON 备份和 ZSB700_ 存档码照样能导入，进度保留；打卡天数上限、仪表盘、导出都按 26 天算。

## v1.3 — 2026-12-05

- **反应力测验加了开始前的模糊状态。** 不管直接点测验还是选了词库再进测验，第一题的单词、音标、选项先是模糊的，看不清也点不到，也不计时；点题目中央的“开始”之后才清晰可见，倒计时才开始。从第二题起按原流程，直接出题计时。超时不计错的规则不变。

## v1.2 — 2026-12-05

- **单张卡片的翻页移进卡片里。** “上一个 / 下一个”原来在卡片下方的导航条里，电脑上离卡片内容太远，现在移到卡片内部顶部、单词和音标附近，中间还显示“第 X / Y 词”；下面的导航条去掉了。行为不变，两端到头时对应按钮置灰禁用。

## v1.1 — 2026-12-05

- **补词：494 → 529 条。** 按 PDF《统招专升本高频词汇》核对，补上了网页里漏的 35 个词（Day 2 的 amaze、ambition 等 7 个，Day 6 的 committee、common，Day 10 的 distinct、domestic 等 6 个，Day 17 的 lie，Day 23 的 severe、shake 等 6 个，Day 24 的 spare、specific 等 12 个和 urgent）。Day 10、Day 24 的标题范围跟着改成 D（17~38）、S（22~43）。PDF 本身只有 529 条，“700词”是书名说法。
- **改成服务器在线版。** 进度、错题本、打卡存在服务器上，换设备打开空间进度都在；页面样子原封不动。GitHub 仓库和 Pages 链接保持静态单文件，不跟着变。
- **修复滑动顶栏。** 在 Muse 里顶栏本来不会跟着滑走，修好了：往下划顶栏滑上去消失，右上角出现“展开菜单”；往上划顶栏滑回来；从打卡计划跳转也恢复平滑滚回顶部。
- **发音闪卡加了视图切换。** 工具栏新增切换按钮，默认还是两列；点一下变成单张卡片，一次只看一张，底部有“上一个 / 下一个”翻页，读完点下一个才到下一个词。
- **短语区“慢速精听”画上了按钮。** 原来只有一个带下划线的文字，能点但看不出来是按钮，现在是看得见的按钮，功能不变，还是慢速朗读短语。
- **反应力测验改了超时规则。** 超时不再自动显示答案，也不再收入错题本，只提示时间到，题目保持可答；之后选错了再按选错处理进错题本。测验介绍也改成只有选错才累计错次。
- **存档兼容。** 旧版导出的备份（JSON 文件、ZSB700_ 存档码）在新版照样能导入，进度保留。
- README 作者改为 TaiYing。

## v1.0 — 2026-12-05

- 泰英用 Gemini 做的原版网页原封不动上线：专升本700词 · 网课配套背单词系统（零基础24天通关版），494 条词。
- 5 个模块：零基础背词法、24天打卡计划、发音闪卡背诵、反应力测验、顽固生词本。
- 美音/英音切换、有道发音、遮中文盲测、顺序连读、4秒/5秒/不限时测验、备份导入（JSON 文件、ZSB700_ 存档码）。
- 上线 GitHub 仓库 erling060512-sudo/700，在线使用链接：https://erling060512-sudo.github.io/700/
