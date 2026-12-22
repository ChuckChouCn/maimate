package com.maimai.favpoc.data

import java.util.Locale

enum class MaimaiConfigCategory(val label: String, val blurb: String) {
    KEYBOARD("键盘类配置", "Tap · 交互 · 押类 · 节奏"),
    SLIDE("星星配置", "穿心 · 夹键 · 路径 · 时序"),
    NAMED("复合命名段", "歌曲与社区命名配置"),
}

enum class MaimaiConfigDetectability(val label: String, val hint: String) {
    STRUCTURE("结构可判", "可直接由音符类型和字段判断"),
    RULE("规则可判", "需要组合位置、间隔等规则"),
    TEMPLATE("模板匹配", "依赖典型片段模板，边界需校准"),
    MANUAL("待校准", "社区叫法先收录，暂不自动下结论"),
}

data class MaimaiConfigEntry(
    val id: String,
    val category: MaimaiConfigCategory,
    val name: String,
    val aliases: List<String>,
    val family: String,
    val summary: String,
    val points: List<String>,
    val notes: List<String> = emptyList(),
    val detectability: MaimaiConfigDetectability,
    val origin: String? = null,
)

/**
 * 舞萌配置词典：以社区叫法为主，别名用于搜索；识别要点是后续接入谱面预览时的候选规则，
 * 不代表已经完成自动检测。边界模糊或尚未统一的词条明确标记为“待校准 / 模板匹配”。
 */
object MaimaiConfigCatalog {

    private val keyboard = MaimaiConfigCategory.KEYBOARD
    private val slide = MaimaiConfigCategory.SLIDE
    private val named = MaimaiConfigCategory.NAMED

    val entries: List<MaimaiConfigEntry> = listOf(
        // ------------------------------------------------------------------
        // 键盘类配置
        // ------------------------------------------------------------------
        MaimaiConfigEntry(
            id = "stair_trill",
            category = keyboard,
            name = "楼梯交互",
            aliases = listOf("楼梯", "位移交互", "爬楼梯", "楼梯配置"),
            family = "交互",
            summary = "左右手交替的同时，位置沿相邻按键同方向连续移动，像上下楼梯。",
            points = listOf(
                "击打位置相邻（1→2→3→4 或反向）且方向一致。",
                "保持较密的单键节奏，间隔在 8 分以内且基本规则。",
                "位置单调推进，持续多步才作为推荐段。",
            ),
            notes = listOf(
                "社区里常直接叫“楼梯”“位移交互”；“楼梯”有时只强调位置行进。",
                "部分语境会把散点、键盘也归进楼梯，边界不是一一对应。",
            ),
            detectability = MaimaiConfigDetectability.RULE,
        ),
        MaimaiConfigEntry(
            id = "anchor_trill",
            category = keyboard,
            name = "轴交互",
            aliases = listOf("锚定交互", "锚点交互", "轴"),
            family = "交互",
            summary = "一个固定按键作为“轴”，另一只手在固定移动点上反复击打，形成固定键加移动键的交替。",
            points = listOf(
                "一个位置每隔一拍反复出现（轴点），另一位置固定穿插。",
                "整体节奏规则，轴点不移动。",
                "移动侧如果增加到两个或更多位置，改算轴三角。",
            ),
            notes = listOf(
                "如果移动侧本身还有多个位置，通常进入轴三角等变种。",
            ),
            detectability = MaimaiConfigDetectability.RULE,
        ),
        MaimaiConfigEntry(
            id = "anchor_triangle",
            category = keyboard,
            name = "轴三角",
            aliases = listOf("轴三角交互", "三角轴交互"),
            family = "交互",
            summary = "固定轴之外有两个或以上移动点，整体形成三角关系的轴交互变种。",
            points = listOf(
                "固定轴位置反复出现。",
                "移动侧在 2 个以上位置之间反复切换，且每个移动点都会重复。",
                "通常有规则间隔，手序围绕轴点轮转。",
            ),
            notes = listOf(
                "若移动侧只固定一个点，归入轴交互；只沿相邻点单向推进则归入楼梯交互。",
            ),
            detectability = MaimaiConfigDetectability.TEMPLATE,
        ),
        MaimaiConfigEntry(
            id = "fixed_track_trill",
            category = keyboard,
            name = "定轨交互",
            aliases = listOf("定轨", "固定轨交互"),
            family = "交互",
            summary = "交互的换位顺序相对固定、可预测，沿固定轨迹反复轮转，而不是两键间静止交替或随机散开。",
            points = listOf(
                "3–4 个落点按固定顺序反复轮转，至少持续 3 轮。",
                "不是单轴往复，也不是单纯沿相邻按键的楼梯推进。",
                "整体可表现为平移、轮转或固定换位。",
            ),
            notes = listOf(
                "来自社区“定轨交互”用法；固定轴加移动点的形状优先归入轴交互 / 轴三角。",
            ),
            detectability = MaimaiConfigDetectability.TEMPLATE,
        ),
        MaimaiConfigEntry(
            id = "steering_wheel_trill",
            category = keyboard,
            name = "方向盘交互",
            aliases = listOf("方向盘", "方向盘配置"),
            family = "交互",
            summary = "双手交替的落点像方向盘一样绕外圈连续旋转移动。",
            points = listOf(
                "落点绕外圈按同一方向轮转，完整经过一圈 8 个位置。",
                "间隔规则，相邻位置连续。",
                "强调绕圈旋转的手感，而非直线推进。",
            ),
            notes = listOf(
                "和楼梯交互的区别在于“绕圈旋转”；需要样例模板避免和圆周散点混淆。",
            ),
            detectability = MaimaiConfigDetectability.TEMPLATE,
        ),
        MaimaiConfigEntry(
            id = "jump_beat_hand",
            category = keyboard,
            name = "绕手跳拍",
            aliases = listOf("绕手", "绕手跳拍配置"),
            family = "拍点与手序",
            summary = "带切分或跳拍节奏，并且落点顺序需要手部交叉、绕行的配置。",
            points = listOf(
                "拍点不落在正拍，呈现跳拍或切分。",
                "落点顺序迫使手序绕行或交叉。",
                "需要同时看节奏与位置，不能只看几何形状。",
            ),
            notes = listOf(
                "“绕手”是手部归属推断，识别器按“跳拍相位 + 大跨度换位”的启发式给推荐段。",
            ),
            detectability = MaimaiConfigDetectability.TEMPLATE,
        ),
        MaimaiConfigEntry(
            id = "jack",
            category = keyboard,
            name = "纵连",
            aliases = listOf("连打", "单键纵连", "同键连打"),
            family = "交互",
            summary = "同一按键连续击打三次以上，位置不变、节奏重复。",
            points = listOf(
                "同一按钮连续出现多个 onset。",
                "间隔通常规则或可重复。",
                "Break、Hold 头也可以算作击打点。",
            ),
            notes = listOf(
                "双押组重复时容易被叫成“押纵连”，和单键纵连分开看。",
            ),
            detectability = MaimaiConfigDetectability.RULE,
        ),
        MaimaiConfigEntry(
            id = "single_double",
            category = keyboard,
            name = "单双",
            aliases = listOf("单双交替", "双单", "单双押"),
            family = "押类",
            summary = "单押与双押交替出现，例如单→双→单→双。",
            points = listOf(
                "相邻击打组的按键数量在 1 和 2 之间交替。",
                "节奏间隔通常有规律。",
            ),
            notes = listOf(
                "可以和双押位移、错位等叠加，必要时用复合标签。",
            ),
            detectability = MaimaiConfigDetectability.RULE,
        ),
        MaimaiConfigEntry(
            id = "double_press",
            category = keyboard,
            name = "双押 / 双压",
            aliases = listOf("双押", "双压", "同时押", "EACH", "双打"),
            family = "押类",
            summary = "两个按键在同一时刻按下，单组或连续出现都算。",
            points = listOf(
                "同一 timing 上出现两个独立按键音符。",
                "解析器里的 simultaneous group 是最直接的判断依据。",
            ),
            notes = listOf(
                "玩家常把“双押”和“双压”混写，词典里合并展示。",
            ),
            detectability = MaimaiConfigDetectability.STRUCTURE,
        ),
        MaimaiConfigEntry(
            id = "double_shift",
            category = keyboard,
            name = "双押位移",
            aliases = listOf("移动双押", "位移双押", "双押移动"),
            family = "押类",
            summary = "连续双押组沿相邻按键有方向地移动。",
            points = listOf(
                "连续 3 组以上双押，组内为 2 押。",
                "组间间隔规则，位置整体相邻移动。",
            ),
            notes = listOf(
                "和“双押扫段”“楼梯”可能词义重叠；连续扫过多个键时更偏扫段。",
            ),
            detectability = MaimaiConfigDetectability.RULE,
        ),
        MaimaiConfigEntry(
            id = "double_sweep",
            category = keyboard,
            name = "双押扫段",
            aliases = listOf("双押扫", "双押扫键", "扫段"),
            family = "押类",
            summary = "连续双押组快速扫过一段按键，强调“扫”的连续移动感。",
            points = listOf(
                "连续多组双押。",
                "位置按同一方向扫过多个按键，间隔较密。",
                "相邻关系可适当放宽。",
            ),
            notes = listOf(
                "与双押位移边界模糊，社区常搭配“扫键 / 外键扫”语境使用。",
            ),
            detectability = MaimaiConfigDetectability.RULE,
        ),
        MaimaiConfigEntry(
            id = "key_sweep",
            category = keyboard,
            name = "扫键",
            aliases = listOf("扫键配置", "外键扫", "扫段"),
            family = "位移与定位",
            summary = "连续单键沿相邻按键快速扫过一段，可以用手指顺势扫过去。",
            points = listOf(
                "连续单键，位置相邻且同方向。",
                "速度较快，一般连续 4 个以上。",
            ),
            notes = listOf(
                "“扫键”也常用于双押扫段或滑条扫，不唯一；可与楼梯叠加标注。",
            ),
            detectability = MaimaiConfigDetectability.RULE,
        ),
        MaimaiConfigEntry(
            id = "scatter",
            category = keyboard,
            name = "散点 / 散打",
            aliases = listOf("散点", "散打", "散键", "散点配置"),
            family = "位移与定位",
            summary = "高速单键在多个不相邻按键间跳转，需要不断定位和位移；社区常把散点、散打、键盘混用。",
            points = listOf(
                "高速单键，位置多样，多非相邻跳转。",
                "不是固定两键交互，也不是单向楼梯。",
            ),
            notes = listOf(
                "叫法重叠严重，识别器按“高速等间隔单键 + 多位置非相邻跳位”的 scoped 规则给推荐段。",
            ),
            detectability = MaimaiConfigDetectability.TEMPLATE,
        ),
        MaimaiConfigEntry(
            id = "beat_locked",
            category = keyboard,
            name = "定拍",
            aliases = listOf("定拍配置", "稳拍"),
            family = "拍点与节奏",
            summary = "击打稳定落在正拍或固定细分网格上，和跳拍、错位拍相对。",
            points = listOf(
                "音符间距与拍点网格对齐。",
                "连续多个间隔一致。",
            ),
            notes = listOf(
                "更接近节奏属性而不是独立几何配置，适合作为附加标签。",
            ),
            detectability = MaimaiConfigDetectability.RULE,
        ),
        MaimaiConfigEntry(
            id = "offbeat",
            category = keyboard,
            name = "跳拍 / 错位拍",
            aliases = listOf("跳拍", "错位拍", "切分拍", "非正拍"),
            family = "拍点与节奏",
            summary = "击打落在正拍之外，或与预期拍点错开的节奏配置；社区常用“跳拍”“错位拍”。",
            points = listOf(
                "音符落在半拍或切分位置。",
                "重音和拍点明显错开，连续出现形成节奏型。",
            ),
            notes = listOf(
                "“错位拍”在不同圈子可能兼指位置错位或拍点错位，按常用定义分开标注。",
            ),
            detectability = MaimaiConfigDetectability.RULE,
        ),
        MaimaiConfigEntry(
            id = "hold_tap",
            category = keyboard,
            name = "Hold 夹 Tap",
            aliases = listOf("长条夹键", "Hold 夹键", "长按压拍", "夹长条"),
            family = "长条与 Touch",
            summary = "Hold 持续期间插入独立 Tap。",
            points = listOf(
                "Hold 持续时间内出现其他 Tap onset。",
                "可以只夹一次，也可以连续夹多个。",
            ),
            notes = listOf(
                "和“锁手拍滑”相近，但 Hold 夹 Tap 不涉及滑条。",
            ),
            detectability = MaimaiConfigDetectability.STRUCTURE,
        ),
        MaimaiConfigEntry(
            id = "touch_interleave",
            category = keyboard,
            name = "内外交互",
            aliases = listOf("Touch 与按键交互", "内外交互配置", "触控交互"),
            family = "长条与 Touch",
            summary = "Touch 区与实体按键交替击打，形成内外手交替。",
            points = listOf(
                "Touch 音符与实体按键轮流出现。",
                "连续 4 个以上且间隔规则。",
            ),
            notes = listOf(
                "如果 Touch 与按键同一时刻出现，那是同时押，不是内外交互。",
            ),
            detectability = MaimaiConfigDetectability.RULE,
        ),

        // ------------------------------------------------------------------
        // 星星配置
        // ------------------------------------------------------------------
        MaimaiConfigEntry(
            id = "through_center",
            category = slide,
            name = "滑穿心 / 穿心",
            aliases = listOf("穿心", "滑穿心", "穿心星", "穿心配置"),
            family = "路径形状",
            summary = "星星轨迹穿过判定区中心，常见于对侧或跨屏滑条，星星头会随路径方向旋转提示。",
            points = listOf(
                "Slide 路径穿过中心区域。",
                "常见于对侧按键之间的直线或折线。",
                "可用路径几何和中心点距离判断。",
            ),
            notes = listOf(
                "可以细分为直穿心、折线穿心；和“错位拍滑 / 锁手拍滑”组合时可叠加标签。",
            ),
            detectability = MaimaiConfigDetectability.RULE,
        ),
        MaimaiConfigEntry(
            id = "straight_through",
            category = slide,
            name = "直穿心",
            aliases = listOf("直线穿心", "直线穿心星"),
            family = "路径形状",
            summary = "对侧按键之间的直线 Slide，轨迹直接穿过中心。",
            points = listOf(
                "Slide 段为直线类型（如 -）。",
                "起终点位于对侧按键，路径经过中心。",
            ),
            notes = listOf(
                "穿心子类，和折线穿心区分。",
            ),
            detectability = MaimaiConfigDetectability.STRUCTURE,
        ),
        MaimaiConfigEntry(
            id = "polyline_through",
            category = slide,
            name = "折线穿心",
            aliases = listOf("折线穿心星", "V 穿心"),
            family = "路径形状",
            summary = "经由拐点或中心折线的穿心路径，例如 V 型路径。",
            points = listOf(
                "Slide 段为折线类型（如 v / V）或包含拐点。",
                "路径穿越中心区域。",
            ),
            notes = listOf(
                "穿心子类；v 与 V 的具体语义要结合解析器再细化。",
            ),
            detectability = MaimaiConfigDetectability.STRUCTURE,
        ),
        MaimaiConfigEntry(
            id = "same_head_fan",
            category = slide,
            name = "同头星星",
            aliases = listOf("同头多星", "同头分叉", "分叉星", "同头配置"),
            family = "多分支",
            summary = "同一个星星头同时或连续接出多条 Slide 路径。",
            points = listOf(
                "一个起点头带多个 Slide 分支。",
                "多条路径共享头部；可表现为同头分叉。",
            ),
            notes = listOf(
                "和“连续多段一笔画”不同：同头强调共享头部，一笔画强调首尾相连。",
            ),
            detectability = MaimaiConfigDetectability.STRUCTURE,
        ),
        MaimaiConfigEntry(
            id = "one_stroke",
            category = slide,
            name = "一笔画",
            aliases = listOf("一笔画配置", "连星", "多段连星"),
            family = "路径形状",
            summary = "连续多段路径首尾相连成 Slide 链，可以一笔连续划完。",
            points = listOf(
                "单条 Slide 含多个顺序连接的路径段，或连续滑条首尾衔接。",
                "路径段数至少 2 段。",
            ),
            notes = listOf(
                "和同头多分支（分叉）不同，一笔画强调路径连续。",
            ),
            detectability = MaimaiConfigDetectability.STRUCTURE,
        ),
        MaimaiConfigEntry(
            id = "wifi_star",
            category = slide,
            name = "WIFI 星星",
            aliases = listOf("WIFI", "WiFi星", "WiFi 星", "扇形星", "w星"),
            family = "路径形状",
            summary = "路径像 WiFi 信号扇形展开的 Slide（Simai 路径类型 w）。",
            points = listOf(
                "Slide 段类型为 w。",
                "通常呈扇形或多向展开形态。",
            ),
            notes = listOf(
                "常见问题是留尾、松手判定；路径类型字段可直接判断。",
            ),
            detectability = MaimaiConfigDetectability.STRUCTURE,
        ),
        MaimaiConfigEntry(
            id = "snake_star",
            category = slide,
            name = "蛇形星",
            aliases = listOf("蛇形", "S 星", "Z 星", "反蛇星"),
            family = "路径形状",
            summary = "S / Z 形平滑曲线 Slide，路径类型 s / z。",
            points = listOf(
                "Slide 段类型为 s 或 z。",
                "平滑曲线，z 为反向 S。",
            ),
            notes = listOf(
                "可以合并为蛇形星总称，细分时再拆 S / Z。",
            ),
            detectability = MaimaiConfigDetectability.STRUCTURE,
        ),
        MaimaiConfigEntry(
            id = "loop_star",
            category = slide,
            name = "转圈星",
            aliases = listOf("转圈", "回旋星", "圈", "p/q 圈"),
            family = "路径形状",
            summary = "回旋或圈形 Slide，路径类型 p / pp / q / qq，或圆弧环绕中心。",
            points = listOf(
                "Slide 段为 p / pp / q / qq 或圆弧类型。",
                "围绕中心旋转，可细分顺逆、单双圈。",
            ),
            notes = listOf(
                "社区常把“圈”作后缀（例如 32 分圈、子弹圈），和方向盘的“绕圈”不是同一物。",
            ),
            detectability = MaimaiConfigDetectability.STRUCTURE,
        ),
        MaimaiConfigEntry(
            id = "clamp_tap",
            category = slide,
            name = "夹键",
            aliases = listOf("夹键配置", "星星夹键", "拍滑夹键"),
            family = "混合配置",
            summary = "在星星头之间或滑条行进、等待期间插入 Tap，海底谭是最常被提到的代表。",
            points = listOf(
                "Slide 等待或滑行区间内出现 Tap onset。",
                "或星星头与 Tap 交替出现，连续形成夹键段。",
            ),
            notes = listOf(
                "和拍滑、锁手拍滑有包含关系；“夹键”强调夹在星星动作中的键。",
            ),
            detectability = MaimaiConfigDetectability.RULE,
        ),
        MaimaiConfigEntry(
            id = "offset_star",
            category = slide,
            name = "错位（星星）",
            aliases = listOf("错位", "错位配置", "星星错位", "海底谭式错位"),
            family = "混合配置",
            summary = "星星头与 Tap 在相邻拍点互换位置、错开出现，典型是海底谭式的“夹键和错位”。",
            points = listOf(
                "星与 Tap 成对交替，两个位置互换谁是星、谁是 Tap。",
                "半拍处穿插 Tap，可按 Umiyuri 模板匹配。",
            ),
            notes = listOf(
                "“错位”也可能泛指位置或拍点错位；词典里限定为星星错位并保留别名。",
            ),
            detectability = MaimaiConfigDetectability.TEMPLATE,
        ),
        MaimaiConfigEntry(
            id = "tap_slide",
            category = slide,
            name = "拍滑",
            aliases = listOf("拍划", "Tap+Slide", "拍滑配置"),
            family = "混合配置",
            summary = "Tap 与 Slide 组合出现的上位叫法，玩家常说“拍滑”。",
            points = listOf(
                "同一段内同时存在 Tap onset 与 Slide 运动或滑条头。",
                "可按是否同时、夹在等待中或滑行中继续细分。",
            ),
            notes = listOf(
                "是上位词，常与夹键、锁手拍滑叠加标注。",
            ),
            detectability = MaimaiConfigDetectability.RULE,
        ),
        MaimaiConfigEntry(
            id = "lock_hand_slide",
            category = slide,
            name = "锁手拍滑",
            aliases = listOf("锁手", "锁手配置"),
            family = "混合配置",
            summary = "一只手被固定按键或长按“锁住”，另一只手同时处理 Tap 和 Slide。",
            points = listOf(
                "一个持续或固定输入锁住单手。",
                "另一侧同时存在 Tap 与 Slide 组合。",
                "拍点与滑条并行推进。",
            ),
            notes = listOf(
                "手部归属属于推断，需要启发式；常与穿心等标签组合。",
            ),
            detectability = MaimaiConfigDetectability.MANUAL,
        ),
        MaimaiConfigEntry(
            id = "cycles_star",
            category = slide,
            name = "CYCLES 星星",
            aliases = listOf("CYCLES", "CYCLES 星", "循环星星"),
            family = "社区命名",
            summary = "社区命名的组合配置：在相对按键上交替出现圆弧组和回旋圈组，常以一拍一组重复。",
            points = listOf(
                "连续 3 组以上等间隔双头 EACH 滑条。",
                "组间在弧星对与 p/q 圈对之间交替。",
                "位置固定在相对按键。",
            ),
            notes = listOf(
                "依赖社区模板和样例；只覆盖该 scoped 变体，不代表全部 CYCLES 写法。",
            ),
            detectability = MaimaiConfigDetectability.TEMPLATE,
        ),
        MaimaiConfigEntry(
            id = "diamond_star",
            category = slide,
            name = "类菱形星星",
            aliases = listOf("类菱形", "菱形星星", "菱形星"),
            family = "社区命名",
            summary = "四条滑条或成对滑条围成近似菱形的社区命名星星配置，容易互相蹭到，需要同时处理。",
            points = listOf(
                "检查四条或成对滑条的端点与方向是否围成菱形。",
                "通常连续或同时出现。",
            ),
            notes = listOf(
                "谱面变体多，需要样例模板，避免硬套误判。",
            ),
            detectability = MaimaiConfigDetectability.TEMPLATE,
        ),
        MaimaiConfigEntry(
            id = "headless_star",
            category = slide,
            name = "无头星",
            aliases = listOf("无头星星", "隐形星", "无头 Slide"),
            family = "头部修饰",
            summary = "没有显示星星头的 Slide（`?` 淡入或 `!` 弹出），需要靠轨迹预判。",
            points = listOf(
                "无头标记 isHeadless 为真。",
                "可细分淡入（?）与弹出（!）。",
            ),
            notes = listOf(
                "和延迟星不同；无头不等于没有判定。",
            ),
            detectability = MaimaiConfigDetectability.STRUCTURE,
        ),
        MaimaiConfigEntry(
            id = "delay_star",
            category = slide,
            name = "延迟星 / 等待星",
            aliases = listOf("延迟起滑", "等待星", "延迟星"),
            family = "时序",
            summary = "星星头出现后等待一段时间才真正起滑。",
            points = listOf(
                "把 delayMs / allDelayMs 和本地拍长比较。",
                "可细分普通延迟与超长等待。",
            ),
            notes = listOf(
                "和变速星不同；延迟只影响起滑时刻。",
            ),
            detectability = MaimaiConfigDetectability.STRUCTURE,
        ),
        MaimaiConfigEntry(
            id = "variable_speed_star",
            category = slide,
            name = "变速星",
            aliases = listOf("变速滑条", "变速星星", "减速拍滑"),
            family = "时序",
            summary = "Slide 滑行速度或持续时间偏离常规拍长，或者随 BPM 变化出现明显快慢变化。",
            points = listOf(
                "allDurationMs / allDelayMs 与本地拍长不一致。",
                "同一配置内多段速度不同，或结合 BPM 变化判断。",
            ),
            notes = listOf(
                "“减速拍滑”是社区对带减速的拍滑配置的说法之一，需结合歌名或样例校准。",
            ),
            detectability = MaimaiConfigDetectability.STRUCTURE,
        ),
        MaimaiConfigEntry(
            id = "overlap_star",
            category = slide,
            name = "叠星",
            aliases = listOf("叠星配置", "滑条重叠", "叠滑"),
            family = "时序",
            summary = "两条或以上 Slide 的运动区间重叠，同时处于滑行状态。",
            points = listOf(
                "至少两条 Slide 的 movement 区间有正长度交集。",
                "可再细分同头叠星与异头叠星。",
            ),
            notes = listOf(
                "同时出现但滑行区间不重叠不算叠星。",
            ),
            detectability = MaimaiConfigDetectability.STRUCTURE,
        ),
        MaimaiConfigEntry(
            id = "return_star",
            category = slide,
            name = "折返星",
            aliases = listOf("折返星配置", "折星", "反向星"),
            family = "路径形状",
            summary = "连续两条 Slide 沿同一路径反向折返，或路径段反向连接。",
            points = listOf(
                "两条 Slide 路径镜像或反向重合。",
                "头部时间接近且有重叠，或连接段方向反转。",
            ),
            notes = listOf(
                "和折返楼梯不同；避免把普通交叉路径误判为折返。",
            ),
            detectability = MaimaiConfigDetectability.RULE,
        ),
        MaimaiConfigEntry(
            id = "staggered_slide_start",
            category = slide,
            name = "错位起滑",
            aliases = listOf("错位起滑星", "错位星", "错位星星"),
            family = "时序",
            summary = "同一组或相邻的 Slide 分支起滑时刻不一致，形成明显错位。",
            points = listOf(
                "多个 Slide 分支的等待或运动开始时刻不同。",
                "可以是同头分支，也可以是相邻头。",
            ),
            notes = listOf(
                "和“错位（星星）”不同：这里强调起滑时刻错开。",
            ),
            detectability = MaimaiConfigDetectability.TEMPLATE,
        ),
        MaimaiConfigEntry(
            id = "double_slide",
            category = slide,
            name = "双押划星",
            aliases = listOf("双押划星配置", "双押带星", "双押+滑条"),
            family = "混合配置",
            summary = "双押与 Slide 同时出现或连续组合，社区常简称“双押划星”。",
            points = listOf(
                "同一击打时刻有两个按键加 Slide 头或滑条。",
                "或双押组连续伴随滑条。",
            ),
            notes = listOf(
                "常和穿心、扫段等连用；若一个头带多分支再加同头星星。",
            ),
            detectability = MaimaiConfigDetectability.RULE,
        ),

        // ------------------------------------------------------------------
        // 复合命名段 / 歌曲命名配置
        // ------------------------------------------------------------------
        MaimaiConfigEntry(
            id = "death_scythe",
            category = named,
            name = "死镰段",
            aliases = listOf("死镰", "死镰配置", "Death Scythe 段"),
            family = "歌曲命名",
            summary = "连续单向相邻按键跑动中穿插或叠加反向圆弧滑条，整体像镰刀扫过。",
            points = listOf(
                "至少 8 个单键相邻同向跑动。",
                "其中至少 2 个圆弧星，弧向与跑动方向相反。",
                "每个滑条与一个独立跑动键重叠，间隔不超过半拍。",
            ),
            notes = listOf(
                "社区命名段；规则来自社区实验性模板，只覆盖典型形态，慢速或变体需要放宽。",
            ),
            detectability = MaimaiConfigDetectability.TEMPLATE,
            origin = "Death Scythe / 死镰",
        ),
        MaimaiConfigEntry(
            id = "vert_ex",
            category = named,
            name = "水神段",
            aliases = listOf("水神", "水神配置", "VERTeX 段"),
            family = "歌曲命名",
            summary = "源自 VERTeX（水神）谱面的社区命名复合段，通常指该曲中代表性的扫键与滑条组合。",
            points = listOf(
                "第一版以歌曲或谱面片段模板匹配为主。",
                "需要补充典型谱面样例后再固化几何规则。",
            ),
            notes = listOf(
                "社区词条，目前没有统一、可独立识别的几何定义，先保留词条和手工标注入口。",
            ),
            detectability = MaimaiConfigDetectability.MANUAL,
            origin = "VERTeX / 水神",
        ),
        MaimaiConfigEntry(
            id = "outlaw",
            category = named,
            name = "如龙段",
            aliases = listOf("如龙", "如龙 2", "如龙2", "Outlaw's Lullaby 段"),
            family = "歌曲命名",
            summary = "连续两组 3 到 4 键的相邻扫动共用端点押，方向相反且长度一致，下一组起点沿方向挪一格。",
            points = listOf(
                "连续两组 3～4 键相邻扫动。",
                "两组共享 EACH 端点，方向相反、长度一致。",
                "每组起点相对上一组沿方向移动一键。",
            ),
            notes = listOf(
                "社区命名段；规则来自 community-attested 模板，覆盖典型变体。",
            ),
            detectability = MaimaiConfigDetectability.TEMPLATE,
            origin = "Outlaw's Lullaby / 如龙 2",
        ),
        MaimaiConfigEntry(
            id = "umiyuri",
            category = named,
            name = "海底谭段",
            aliases = listOf("海底谭", "ウミユリ", "Umiyuri", "海底谭配置"),
            family = "歌曲命名",
            summary = "一拍一组的星与 Tap 对在两个按键间交替，星和 Tap 互换位置，并在半拍处穿插 Tap。",
            points = listOf(
                "至少 4 组一拍间隔的星 / Tap 对。",
                "两个按键间交替哪边是星。",
                "每半拍穿插一个 Tap，上一组星在下一组附近起滑。",
            ),
            notes = listOf(
                "社区命名族，路径形状不限；当前规则是 scoped 模板，不覆盖全部海底谭变体。",
            ),
            detectability = MaimaiConfigDetectability.TEMPLATE,
            origin = "ウミユリ海底譚 / 海底谭",
        ),
        MaimaiConfigEntry(
            id = "big_bang",
            category = named,
            name = "大宇宙",
            aliases = listOf("大宇宙配置"),
            family = "社区命名",
            summary = "社区术语里已经出现的命名配置，目前公开资料里还没有统一、可复述的几何定义。",
            points = listOf(
                "先作为词典词条收录。",
                "需要收集典型谱面片段后再补充识别规则。",
            ),
            notes = listOf(
                "暂不参与自动识别，避免凭印象误标。",
            ),
            detectability = MaimaiConfigDetectability.MANUAL,
        ),
        MaimaiConfigEntry(
            id = "bullet_circle",
            category = named,
            name = "子弹圈",
            aliases = listOf("子弹圈配置"),
            family = "社区命名",
            summary = "社区常用的一种圈类配置叫法，直觉上和高密度转圈、圆弧星组合有关，但具体边界待校准。",
            points = listOf(
                "先保留词条，后续从转圈星、变速星、高密度圆弧模板中验证。",
            ),
            notes = listOf(
                "定义未统一，暂不自动下结论。",
            ),
            detectability = MaimaiConfigDetectability.MANUAL,
        ),
    )

    val categoryCounts: Map<MaimaiConfigCategory, Int> = entries.groupingBy { it.category }.eachCount()

    fun search(
        query: String,
        category: MaimaiConfigCategory? = null,
    ): List<MaimaiConfigEntry> {
        val pool = if (category == null) entries else entries.filter { it.category == category }
        val q = normalize(query)
        if (q.isEmpty()) return pool

        return pool.mapIndexedNotNull { index, entry ->
            val names = buildList {
                add(entry.name)
                add(entry.id)
                addAll(entry.aliases)
            }.map(::normalize)
            val haystack = buildList {
                addAll(names)
                add(normalize(entry.family))
                add(normalize(entry.summary))
                entry.origin?.let { add(normalize(it)) }
                addAll(entry.points.map(::normalize))
                addAll(entry.notes.map(::normalize))
            }
            if (haystack.none { it.contains(q) }) return@mapIndexedNotNull null

            val rank = when {
                names.any { it == q } -> 0
                names.any { it.startsWith(q) } -> 1
                names.any { it.contains(q) } -> 2
                else -> 3
            }
            Triple(entry, rank, index)
        }.sortedWith(
            compareBy<Triple<MaimaiConfigEntry, Int, Int>> { it.second }
                .thenBy { it.third },
        ).map { it.first }
    }

    private fun normalize(value: String): String =
        value.trim().lowercase(Locale.ROOT)
}
