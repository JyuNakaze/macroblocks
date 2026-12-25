package com.macroblocks.uicore.editor;

import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.ir.BlockOp;
import com.macroblocks.core.ir.CustomBlockDef;
import com.macroblocks.core.ir.CustomBlockParam;
import com.macroblocks.core.ir.CustomBlockPart;
import com.macroblocks.core.ir.ExprOp;
import com.macroblocks.core.ir.InfoCatalog;
import com.macroblocks.core.ir.TriggerType;
import com.macroblocks.core.ir.VariableDef;
import com.macroblocks.core.value.ValueType;
import com.macroblocks.uicore.model.EditorBlock;
import com.macroblocks.uicore.model.EditorExpr;
import com.macroblocks.uicore.model.EditorThread;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Categorized block and expression prototypes displayed in the WYSIWYG drawer
 * across 7 Minecraft-themed categories, with concise Chinese hover explanations.
 */
public final class ToolboxPalette {
    public enum Category {
        FLOW("Flow", "流程", 0xFF2D6CC0),
        OPERATORS("Operators", "运算", 0xFF1B8EA3),
        INFORMATION("Info", "信息", 0xFF3A6D8C),
        ACTIONS("Actions", "动作", 0xFF2E8B57),
        VARIABLES("Variables", "变量", 0xFFC86A28),
        LISTS("Lists", "列表", 0xFF6B5B95),
        CUSTOM("Custom", "自定义", 0xFF7E3AF2);

        public final String label;
        public final String zhLabel;
        public final int color;

        Category(String label, String zhLabel, int color) {
            this.label = label;
            this.zhLabel = zhLabel;
            this.color = color;
        }
    }

    public enum EntryKind {
        THREAD_HAT,
        BLOCK,
        EXPR
    }

    public static final class PaletteEntry {
        private final Category category;
        private final EntryKind kind;
        private final String label;
        private final String zhTitle;
        private final String zhDescription;
        private final int color;
        private final EditorThread threadPrototype;
        private final EditorBlock blockPrototype;
        private final EditorExpr exprPrototype;
        private final String dynamicVarName;
        private final boolean dynamicVarIsList;
        private final boolean requiresBaritone;

        private PaletteEntry(
                Category category,
                EntryKind kind,
                String label,
                String zhTitle,
                String zhDescription,
                int color,
                EditorThread threadPrototype,
                EditorBlock blockPrototype,
                EditorExpr exprPrototype,
                String dynamicVarName,
                boolean dynamicVarIsList
        ) {
            this(category, kind, label, zhTitle, zhDescription, color, threadPrototype, blockPrototype, exprPrototype, dynamicVarName, dynamicVarIsList, false);
        }

        private PaletteEntry(
                Category category,
                EntryKind kind,
                String label,
                String zhTitle,
                String zhDescription,
                int color,
                EditorThread threadPrototype,
                EditorBlock blockPrototype,
                EditorExpr exprPrototype,
                String dynamicVarName,
                boolean dynamicVarIsList,
                boolean requiresBaritone
        ) {
            this.category = category;
            this.kind = kind;
            this.label = label;
            this.zhTitle = zhTitle;
            this.zhDescription = zhDescription;
            this.color = color;
            this.threadPrototype = threadPrototype;
            this.blockPrototype = blockPrototype;
            this.exprPrototype = exprPrototype;
            this.dynamicVarName = dynamicVarName;
            this.dynamicVarIsList = dynamicVarIsList;
            this.requiresBaritone = requiresBaritone;
        }

        public Category getCategory() {
            return category;
        }

        public EntryKind getKind() {
            return kind;
        }

        public String getLabel() {
            return label;
        }

        public String getZhTitle() {
            return zhTitle;
        }

        public String getZhDescription() {
            return zhDescription;
        }

        public int getColor() {
            return color;
        }

        public EditorThread getThreadPrototype() {
            return threadPrototype;
        }

        public EditorBlock getBlockPrototype() {
            return blockPrototype;
        }

        public EditorExpr getExprPrototype() {
            return exprPrototype;
        }

        public String getDynamicVarName() {
            return dynamicVarName;
        }

        public boolean isDynamicVarIsList() {
            return dynamicVarIsList;
        }

        public boolean isRequiresBaritone() {
            return requiresBaritone;
        }

        public EditorThread instantiateThread(double x, double y) {
            EditorThread copy = threadPrototype.deepCopy(true);
            copy.setX(x);
            copy.setY(y);
            return copy;
        }

        public EditorBlock instantiateBlock() {
            return blockPrototype.deepCopy(true);
        }

        public EditorExpr instantiateExpr() {
            return exprPrototype.deepCopy();
        }
    }

    private final Map<Category, List<PaletteEntry>> entriesByCategory =
            new EnumMap<Category, List<PaletteEntry>>(Category.class);
    private Category selectedCategory = Category.FLOW;
    private int scrollOffset = 0;

    public ToolboxPalette() {
        for (Category c : Category.values()) {
            entriesByCategory.put(c, new ArrayList<PaletteEntry>());
        }
        registerDefaults();
    }

    private void registerDefaults() {
        registerFlowDefaults();
        registerOperatorsDefaults();
        registerInformationDefaults();
        registerActionsDefaults();
        registerVariableDefaults(Collections.<VariableDef>emptyList());
        registerListDefaults(Collections.<VariableDef>emptyList());
        setCustomBlockNames(Collections.<String>emptyList());
    }

    private void registerFlowDefaults() {
        List<PaletteEntry> flow = entriesByCategory.get(Category.FLOW);
        flow.clear();

        addThread(
                Category.FLOW,
                "On ...",
                "线程触发入口",
                "拖入画布创建新线程；触发方式可选按下热键、脚本加载时、收到广播、条件成立时（点击录制热键）；重入策略可选开关切换、重新开始、忽略重复；P 为优先级（默认 0，数值越大越优先）。",
                0xFFD97706,
                TriggerType.HOTKEY
        );

        EditorBlock whileBlk = new EditorBlock(null, BlockOp.WHILE);
        whileBlk.setCondition(null);
        addBlock(
                Category.FLOW,
                "while < >",
                "条件循环",
                "当菱形条件为真时重复执行内部指令。默认全速执行；若单轮内无状态变化（如等待/轮询）将自动每刻让出一次，并由 Gas 与 1.5ms 熔断防止卡死。",
                whileBlk
        );

        EditorBlock repeatBlk = new EditorBlock(null, BlockOp.REPEAT);
        repeatBlk.setCountExpr(EditorExpr.number(5));
        addBlock(
                Category.FLOW,
                "repeat ( )",
                "固定次数循环",
                "按圆角数值指定的次数全速重复执行内部指令；遇到等待或每刻动作时自动让出等待完成。",
                repeatBlk
        );

        EditorBlock forBlk = new EditorBlock(null, BlockOp.FOR);
        forBlk.setVarName("i");
        forBlk.setFromExpr(EditorExpr.number(1));
        forBlk.setToExpr(EditorExpr.number(10));
        forBlk.setStepExpr(EditorExpr.number(1));
        addBlock(
                Category.FLOW,
                "for (i) from 1 to 10 by 1",
                "计数循环 for",
                "用局部变量 i 从起始值按步长递增或递减全速遍历至目标值；可从头部直接拖出 i 的引用胶囊在循环体内使用。",
                forBlk
        );

        EditorBlock ifBlk = new EditorBlock(null, BlockOp.IF);
        ifBlk.setCondition(null);
        addBlock(
                Category.FLOW,
                "if < >",
                "条件分支 if",
                "当菱形条件为真时执行内部指令；可下方衔接 else if 或 else。",
                ifBlk
        );

        EditorBlock elseIfBlk = new EditorBlock(null, BlockOp.ELSE_IF);
        elseIfBlk.setCondition(null);
        addBlock(
                Category.FLOW,
                "else if < >",
                "否则如果 else if",
                "只能接在 if 或上一个 else if 下方；前序分支未命中且本条件为真时执行。",
                elseIfBlk
        );

        addBlock(
                Category.FLOW,
                "else",
                "否则 else",
                "只能接在 if 或 else if 下方作为分支终点；前序条件均未命中时执行。",
                new EditorBlock(null, BlockOp.ELSE)
        );

        EditorBlock waitTicks = new EditorBlock(null, BlockOp.WAIT_TICKS);
        waitTicks.setTicksExpr(EditorExpr.number(20));
        addBlock(
                Category.FLOW,
                "wait ( ) ticks",
                "等待指定刻数",
                "暂停当前线程若干游戏刻（20 刻 = 1 秒），不阻塞其他线程。",
                waitTicks
        );

        EditorBlock waitUntil = new EditorBlock(null, BlockOp.WAIT_UNTIL);
        waitUntil.setCondition(null);
        addBlock(
                Category.FLOW,
                "wait until < >",
                "等待条件成立",
                "持续等待直至菱形条件表达式为真再继续执行。",
                waitUntil
        );

        addBlock(
                Category.FLOW,
                "break",
                "跳出循环",
                "立即终止当前所在的 while、repeat 或 for 循环（平底终止块，不可继续下接）。",
                new EditorBlock(null, BlockOp.BREAK)
        );
        addBlock(
                Category.FLOW,
                "continue",
                "跳过本轮",
                "跳过当前循环剩余指令，直接进入下一轮判断。",
                new EditorBlock(null, BlockOp.CONTINUE)
        );
        addBlock(
                Category.FLOW,
                "stop thread",
                "停止线程",
                "立即终止当前线程并释放它占用的虚拟按键请求。",
                new EditorBlock(null, BlockOp.STOP_THREAD)
        );

        EditorBlock logBlk = new EditorBlock(null, BlockOp.LOG);
        logBlk.setLogLevel(LogLevel.INFO);
        logBlk.setValueExpr(EditorExpr.string("hello"));
        addBlock(
                Category.FLOW,
                "log ( )",
                "输出客户端日志",
                "在客户端聊天栏与日志中输出调试文本或数值，不发送到服务端。",
                logBlk
        );

        EditorBlock displayBlk = new EditorBlock(null, BlockOp.DISPLAY);
        displayBlk.setValueExpr(EditorExpr.string(""));
        addBlock(
                Category.FLOW,
                "display ( )",
                "调试 HUD 显示",
                "在左上角调试 HUD 中实时显示指定内容（默认白色，支持 <br>、<b>、<h1>、<font color=...> 等 HTML 标记）；停止输出 5 秒后自动消失。",
                displayBlk
        );

        EditorBlock broadcast = new EditorBlock(null, BlockOp.BROADCAST);
        broadcast.setMessage("event");
        addBlock(
                Category.FLOW,
                "broadcast",
                "发送线程消息",
                "向本脚本内所有监听同名消息的 On Message 线程发送触发信号。",
                broadcast
        );
    }

    private void registerOperatorsDefaults() {
        List<PaletteEntry> ops = entriesByCategory.get(Category.OPERATORS);
        ops.clear();

        addExpr(Category.OPERATORS, "( ) + ( )", "加法运算", "支持数值相加，以及三维向量相加。", binaryExpr(ExprOp.ADD, EditorExpr.number(0), EditorExpr.number(0)));
        addExpr(Category.OPERATORS, "( ) - ( )", "减法运算", "支持数值相减，以及三维向量相减。", binaryExpr(ExprOp.SUB, EditorExpr.number(0), EditorExpr.number(0)));
        addExpr(Category.OPERATORS, "( ) * ( )", "乘法运算", "支持数值相乘、向量数乘缩放及向量逐分量相乘。", binaryExpr(ExprOp.MUL, EditorExpr.number(0), EditorExpr.number(0)));
        addExpr(Category.OPERATORS, "( ) / ( )", "除法运算", "支持数值相除及向量除以标量/向量（除数为 0 时返回 0）。", binaryExpr(ExprOp.DIV, EditorExpr.number(0), EditorExpr.number(0)));
        addExpr(Category.OPERATORS, "( ) % ( )", "取模求余", "计算除法的余数（除数为 0 时返回 0）。", binaryExpr(ExprOp.MOD, EditorExpr.number(0), EditorExpr.number(0)));
        addExpr(Category.OPERATORS, "( ) ^ ( )", "乘方运算", "计算左侧底数的右侧次幂。", binaryExpr(ExprOp.POW, EditorExpr.number(0), EditorExpr.number(0)));
        addExpr(Category.OPERATORS, "random (0) to (0)", "区间随机数", "生成指定上下限之间的随机浮点数（自动处理大小顺序）。", binaryExpr(ExprOp.RANDOM_RANGE, EditorExpr.number(0), EditorExpr.number(0)));
        addExpr(Category.OPERATORS, "min of (0) and (0)", "取最小值", "返回两个数值中较小的一个。", binaryExpr(ExprOp.MIN, EditorExpr.number(0), EditorExpr.number(0)));
        addExpr(Category.OPERATORS, "max of (0) and (0)", "取最大值", "返回两个数值中较大的一个。", binaryExpr(ExprOp.MAX, EditorExpr.number(0), EditorExpr.number(0)));

        EditorExpr mathUnaryExpr = new EditorExpr(ExprOp.MATH_UNARY);
        mathUnaryExpr.setInfoProp("ABS");
        mathUnaryExpr.setLeft(EditorExpr.number(0));
        addExpr(Category.OPERATORS, "[abs v] of (0)", "数学函数", "对数值执行绝对值、取整、平方根、三角/反三角函数、对数或角度弧度互转。", mathUnaryExpr);

        addExpr(Category.OPERATORS, "<( ) = ( )>", "相等判断", "比较左右两值是否相等，返回布尔值。", binaryExpr(ExprOp.EQ, null, null));
        addExpr(Category.OPERATORS, "<( ) != ( )>", "不等判断", "比较左右两值是否不相等，返回布尔值。", binaryExpr(ExprOp.NEQ, null, null));
        addExpr(Category.OPERATORS, "<( ) < ( )>", "小于判断", "判断左侧数值是否小于右侧数值。", binaryExpr(ExprOp.LT, null, null));
        addExpr(Category.OPERATORS, "<( ) <= ( )>", "小于等于", "判断左侧数值是否小于或等于右侧数值。", binaryExpr(ExprOp.LTE, null, null));
        addExpr(Category.OPERATORS, "<( ) > ( )>", "大于判断", "判断左侧数值是否大于右侧数值。", binaryExpr(ExprOp.GT, null, null));
        addExpr(Category.OPERATORS, "<( ) >= ( )>", "大于等于", "判断左侧数值是否大于或等于右侧数值。", binaryExpr(ExprOp.GTE, null, null));

        addExpr(Category.OPERATORS, "<< > and < >>", "逻辑与", "当左右两个条件同时为真时返回真（支持短路）。", binaryExpr(ExprOp.AND, null, null));
        addExpr(Category.OPERATORS, "<< > or < >>", "逻辑或", "当左右两个条件任意一个为真时返回真（支持短路）。", binaryExpr(ExprOp.OR, null, null));
        addExpr(Category.OPERATORS, "<< > xor < >>", "逻辑异或", "当左右两个条件真假不同（一真一假）时返回真。", binaryExpr(ExprOp.XOR, null, null));

        EditorExpr notExpr = new EditorExpr(ExprOp.NOT);
        notExpr.setLeft(null);
        addExpr(Category.OPERATORS, "<not < >>", "逻辑非", "对内嵌条件的结果取反。", notExpr);

        EditorExpr textExpr = new EditorExpr(ExprOp.CONCAT);
        textExpr.getParts().add(EditorExpr.string(""));
        textExpr.getParts().add(EditorExpr.string(""));
        addExpr(Category.OPERATORS, "text ( ) ( ) (+)", "文本拼接 text", "将多段文本、数值或变量拼接为字符串；点击末尾 + 按钮可增加拼接槽位，超过 2 个时可点 - 移除末尾槽位。", textExpr);

        EditorExpr vecExpr = new EditorExpr(ExprOp.CONST_VEC3);
        vecExpr.setXExpr(EditorExpr.number(0));
        vecExpr.setYExpr(EditorExpr.number(0));
        vecExpr.setZExpr(EditorExpr.number(0));
        addExpr(Category.OPERATORS, "vec (x) (y) (z)", "构造三维向量", "按 X/Y/Z 坐标构造 Vector3 值。", vecExpr);

        EditorExpr vecUnaryExpr = new EditorExpr(ExprOp.VEC3_UNARY);
        vecUnaryExpr.setInfoProp("LENGTH");
        vecUnaryExpr.setLeft(null);
        addExpr(Category.OPERATORS, "( ) [length v]", "单向量运算", "提取向量 X/Y/Z 分量、计算模长 length 或归一化单位向量 norm。", vecUnaryExpr);

        EditorExpr vecBinaryExpr = new EditorExpr(ExprOp.VEC3_BINARY);
        vecBinaryExpr.setInfoProp("DOT");
        vecBinaryExpr.setLeft(null);
        vecBinaryExpr.setRight(null);
        addExpr(Category.OPERATORS, "( ) [dot v] ( )", "双向量运算", "支持夹角(angle)、限长(clamp)、叉积(cross)、点积(dot)、距离(dist)、分量最值(min/max)、投影(project)与缩放(scale)。", vecBinaryExpr);
    }

    private void registerInformationDefaults() {
        List<PaletteEntry> info = entriesByCategory.get(Category.INFORMATION);
        info.clear();

        // A. Player Self
        addExpr(Category.INFORMATION, "player", "玩家属性", "读取玩家生命、饥饿、饱和度、护甲、经验、攻击冷却或游戏模式等数值。", makeInfo(ExprOp.INFO_PLAYER));
        addExpr(Category.INFORMATION, "nav", "导航与姿态向量", "读取玩家坐标、眼睛坐标、视线/速度向量、朝向角与移动速率。", makeInfo(ExprOp.INFO_NAV));
        addExpr(Category.INFORMATION, "player state", "玩家状态判断", "判断玩家是否在地面、潜行、疾跑、游泳、水中、着火或使用物品等。", makeInfo(ExprOp.INFO_PLAYER_STATE));
        EditorExpr effectExpr = makeInfo(ExprOp.INFO_EFFECT);
        effectExpr.setItemIdExpr(EditorExpr.string("minecraft:speed"));
        addExpr(Category.INFORMATION, "effect", "药水效果数值", "读取指定药水效果的剩余 Tick 数或等级（无该效果返回 0）。", effectExpr);
        EditorExpr hasEffectExpr = new EditorExpr(ExprOp.INFO_HAS_EFFECT);
        hasEffectExpr.setItemIdExpr(EditorExpr.string("minecraft:poison"));
        addExpr(Category.INFORMATION, "has effect", "是否拥有药水效果", "当玩家当前拥有指定药水效果时返回真。", hasEffectExpr);

        // B. Inventory & Equipment
        addExpr(Category.INFORMATION, "hand", "手持与快捷栏", "读取主/副手物品 ID、数量、耐久、当前快捷栏槽位或背包空格数。", makeInfo(ExprOp.INFO_HAND));
        addExpr(Category.INFORMATION, "armor", "装备槽位信息", "读取头盔、胸甲、护腿或靴子的物品 ID、耐久或耐久百分比。", makeInfo(ExprOp.INFO_ARMOR));
        EditorExpr slotExpr = makeInfo(ExprOp.INFO_SLOT);
        slotExpr.setInfoTarget("PLAYER");
        slotExpr.setIndexExpr(EditorExpr.number(0));
        addExpr(Category.INFORMATION, "slot", "按格位查物品", "按区域（背包 0~40 / 容器 0~N-1，支持数字变量）读取物品 ID、数量或耐久。", slotExpr);
        EditorExpr itemExpr = makeInfo(ExprOp.INFO_ITEM);
        itemExpr.setItemIdExpr(EditorExpr.string("minecraft:torch"));
        addExpr(Category.INFORMATION, "item", "按物品查背包", "查找物品槽位、总数或冷却进度（0.0 ~ 1.0，支持字符串变量）。", itemExpr);

        // C. Crosshair, Blocks & Terrain
        EditorExpr targetExpr = makeInfo(ExprOp.INFO_TARGET);
        targetExpr.setMaxDistanceExpr(EditorExpr.number(5));
        addExpr(Category.INFORMATION, "target", "准星射线目标", "沿视线检测指定距离内的方块或实体（距离填 -1 为全渲染范围）。", targetExpr);
        EditorExpr blockAtExpr = makeInfo(ExprOp.INFO_BLOCK_AT);
        blockAtExpr.setLeft(makeZeroVec3());
        addExpr(Category.INFORMATION, "block at", "坐标方块信息", "读取指定坐标的方块 ID、群系、光照等级或地表最高 Y 值。", blockAtExpr);
        EditorExpr blockStateExpr = makeInfo(ExprOp.INFO_BLOCK_STATE);
        blockStateExpr.setLeft(makeZeroVec3());
        addExpr(Category.INFORMATION, "block at is", "坐标方块状态", "判断指定坐标方块是否为固体、空气、流体、危险方块或已加载。", blockStateExpr);
        EditorExpr findBlockExpr = makeInfo(ExprOp.INFO_FIND_BLOCK);
        findBlockExpr.setItemIdExpr(EditorExpr.string("minecraft:diamond_ore"));
        findBlockExpr.setMaxDistanceExpr(EditorExpr.number(16));
        addExpr(Category.INFORMATION, "find block", "范围查找方块", "在半径内查找目标方块（半径填 -1 为已加载全渲染范围）。", findBlockExpr);

        // D. Entities & Mobs
        EditorExpr nearestExpr = makeInfo(ExprOp.INFO_NEAREST_ENTITY);
        nearestExpr.setMaxDistanceExpr(EditorExpr.number(32));
        addExpr(Category.INFORMATION, "nearest", "最近实体属性", "获取半径内最近指定分类实体的坐标、距离、朝向或数量（-1 为全渲染范围）。", nearestExpr);
        EditorExpr nearestStateExpr = makeInfo(ExprOp.INFO_NEAREST_ENTITY_STATE);
        nearestStateExpr.setMaxDistanceExpr(EditorExpr.number(32));
        addExpr(Category.INFORMATION, "nearest state", "最近实体状态", "判断半径内匹配实体是否存在、面向玩家、无遮挡或着火（-1 为全渲染范围）。", nearestStateExpr);

        // E. World, Client & Input
        addExpr(Category.INFORMATION, "world", "世界与系统信息", "读取时间、天数、维度、在线人数、延迟、FPS、聊天及标题文本等。", makeInfo(ExprOp.INFO_WORLD));
        addExpr(Category.INFORMATION, "client", "客户端与天气状态", "判断界面打开、窗口聚焦、白天、下雨、雷暴、单人模式或鼠标刚移动。", makeInfo(ExprOp.INFO_CLIENT_STATE));

        EditorExpr keyDown = new EditorExpr(ExprOp.IS_KEY_DOWN);
        keyDown.setKeyCombo("W");
        addExpr(Category.INFORMATION, "key down", "实体按键是否按下", "检测实体物理按键或组合键（如 W、LCTRL+M）是否正被按下；点击录键框后直接按下按键即可录制。", keyDown);

        // Optional Baritone pathing status (auto-unlocked when Baritone is installed)
        addBaritoneExpr(Category.INFORMATION, "baritone 运行中", "Baritone 运行中", "当 Baritone 正在寻路或执行后台任务时返回真，可用于衔接 wait until。", new EditorExpr(ExprOp.INFO_BARITONE_RUNNING));
    }

    private static EditorExpr makeInfo(ExprOp op) {
        EditorExpr e = new EditorExpr(op);
        String p = InfoCatalog.defaultPrimaryKey(op);
        if (!p.isEmpty()) {
            e.setInfoProp(p);
        }
        String t = InfoCatalog.defaultSecondaryKey(op);
        if (!t.isEmpty()) {
            e.setInfoTarget(t);
        }
        return e;
    }

    private static EditorExpr makeZeroVec3() {
        EditorExpr v = new EditorExpr(ExprOp.CONST_VEC3);
        v.setXExpr(EditorExpr.number(0));
        v.setYExpr(EditorExpr.number(0));
        v.setZExpr(EditorExpr.number(0));
        return v;
    }

    private void registerActionsDefaults() {
        List<PaletteEntry> actions = entriesByCategory.get(Category.ACTIONS);
        actions.clear();

        // 1. 逻辑按键
        EditorBlock keyAction = new EditorBlock(null, BlockOp.KEY_ACTION);
        keyAction.setLogicalKey(LogicalKey.FORWARD);
        keyAction.setActionMode("PRESS");
        addBlock(Category.ACTIONS, "key", "逻辑按键控制", "点按、非阻塞按住、松开指定逻辑键或释放全部逻辑键；逻辑动作优先级高于物理模拟与冲突玩家按键。", keyAction);

        EditorBlock keyHold = new EditorBlock(null, BlockOp.KEY_HOLD);
        keyHold.setLogicalKey(LogicalKey.FORWARD);
        keyHold.setTicksExpr(EditorExpr.number(20));
        addBlock(Category.ACTIONS, "hold key", "持续按住按键", "阻塞当前线程按住指定逻辑键若干刻（20 刻 = 1 秒）。", keyHold);

        // 2. 物理键鼠模拟（AHK 模式，优先级低于逻辑动作）
        EditorBlock rawKey = new EditorBlock(null, BlockOp.RAW_KEY);
        rawKey.setKeyCombo("W");
        rawKey.setActionMode("TAP");
        addBlock(Category.ACTIONS, "raw key", "物理按键模拟", "点击录键框录制单键或多键组合（如 Ctrl+Shift+M）；仅作用于游戏内，优先级低于逻辑动作。", rawKey);

        EditorBlock mouseAction = new EditorBlock(null, BlockOp.MOUSE_ACTION);
        mouseAction.setActionTarget("LEFT");
        mouseAction.setActionMode("CLICK");
        addBlock(Category.ACTIONS, "mouse", "鼠标按键与滚轮", "模拟游戏内左键、右键、中键的点击/按住/松开，或滚轮上下滚动。", mouseAction);

        EditorBlock mouseMove = new EditorBlock(null, BlockOp.MOUSE_MOVE);
        mouseMove.setYawExpr(EditorExpr.number(0));
        mouseMove.setPitchExpr(EditorExpr.number(0));
        mouseMove.setActionMode("RELATIVE");
        addBlock(Category.ACTIONS, "mouse move", "移动鼠标指针", "按相对像素偏移视角/光标，或在打开界面时移至绝对窗口像素坐标。", mouseMove);

        // 3. 视角与人称
        EditorBlock lookAction = new EditorBlock(null, BlockOp.LOOK_ACTION);
        lookAction.setActionMode("ABSOLUTE");
        lookAction.setYawExpr(EditorExpr.number(0));
        lookAction.setPitchExpr(EditorExpr.number(0));
        lookAction.setDurationTicksExpr(EditorExpr.number(10));
        addBlock(Category.ACTIONS, "look", "平滑转向视角", "绝对转向走最短弧，相对偏移连续累加 Yaw；Pitch 自动钳位至 [-90, 90]。", lookAction);

        EditorBlock lookAt = new EditorBlock(null, BlockOp.LOOK_AT);
        lookAt.setTargetPosExpr(makeZeroVec3());
        lookAt.setDurationTicksExpr(EditorExpr.number(10));
        addBlock(Category.ACTIONS, "look at", "平滑瞄准坐标", "自动计算眼睛到目标三维坐标的角度并平滑转向，可直接接入 find block / nearest 结果。", lookAt);

        EditorBlock cameraView = new EditorBlock(null, BlockOp.CAMERA_VIEW);
        cameraView.setActionMode("FIRST_PERSON");
        addBlock(Category.ACTIONS, "camera", "切换人称视角", "在第一人称、第三人称背面、第三人称正面之间切换。", cameraView);

        // 4. 快捷栏与槽位搬运
        EditorBlock selSlot = new EditorBlock(null, BlockOp.SELECT_SLOT);
        selSlot.setSlotExpr(EditorExpr.number(0));
        addBlock(Category.ACTIONS, "select slot", "切换快捷栏格位", "直接切换当前快捷栏选中格位（0~8），高优先级线程优先。", selSlot);

        EditorBlock moveSlot = new EditorBlock(null, BlockOp.MOVE_SLOT);
        moveSlot.setActionTarget("PLAYER");
        moveSlot.setSlotExpr(EditorExpr.number(0));
        moveSlot.setSecondaryTarget("PLAYER");
        moveSlot.setToSlotExpr(EditorExpr.number(9));
        moveSlot.setCountExpr(EditorExpr.number(-1));
        addBlock(Category.ACTIONS, "move slot", "定向搬运槽位物品", "从 A 区域槽位搬运指定数量到 B 区域槽位（-1 为全部：空移入/同类合并/不同交换）。", moveSlot);

        EditorBlock quickMove = new EditorBlock(null, BlockOp.QUICK_MOVE_SLOT);
        quickMove.setActionTarget("CONTAINER");
        quickMove.setSlotExpr(EditorExpr.number(0));
        addBlock(Category.ACTIONS, "quick move from", "快速转移槽位", "对指定区域的槽位执行 Shift+左键 快速转移（未打开容器或越界时安全跳过）。", quickMove);

        // 5. 世界、方块与实体直接交互
        EditorBlock handAction = new EditorBlock(null, BlockOp.HAND_ACTION);
        handAction.setActionMode("USE_MAIN");
        addBlock(Category.ACTIONS, "hand", "使用/停止手持物品", "直接触发主手或副手使用物品，或主动停止使用（松弓/放下盾牌）。", handAction);

        EditorBlock interactBlock = new EditorBlock(null, BlockOp.INTERACT_BLOCK);
        interactBlock.setActionTarget("INTERACT");
        interactBlock.setTargetPosExpr(makeZeroVec3());
        interactBlock.setActionMode("AUTO");
        addBlock(Category.ACTIONS, "block", "方块操作（交互/放置/破坏）", "对触及范围内的目标坐标执行右键交互、主/副手放置方块、持续破坏或单刻敲击。", interactBlock);

        EditorBlock interactEntity = new EditorBlock(null, BlockOp.INTERACT_ENTITY);
        interactEntity.setActionTarget("HOSTILE");
        interactEntity.setRangeExpr(EditorExpr.number(4.5));
        interactEntity.setActionMode("ATTACK");
        addBlock(Category.ACTIONS, "interact entity", "攻击/交互最近实体", "对范围内最近匹配分类实体执行攻击或右键交互（半径 -1 为客户端最大触及范围）。", interactEntity);

        // 6. 聊天、命令、会话与本地反馈
        EditorBlock chatAction = new EditorBlock(null, BlockOp.CHAT_ACTION);
        chatAction.setActionMode("SEND_CHAT");
        chatAction.setValueExpr(EditorExpr.string("hello"));
        addBlock(Category.ACTIONS, "chat", "发送聊天/执行命令（敏感）", "发送公屏聊天或执行斜杠命令。导入外部脚本时将被安全扫描器拦截提醒。", chatAction);

        EditorBlock sessionAction = new EditorBlock(null, BlockOp.SESSION_ACTION);
        sessionAction.setActionMode("DISCONNECT");
        addBlock(Category.ACTIONS, "session", "断线/重生（敏感）", "断开当前服务器连接（Auto-Log 敏感动作）或在死亡界面触发重生。", sessionAction);

        EditorBlock notifyAction = new EditorBlock(null, BlockOp.NOTIFY_ACTION);
        notifyAction.setActionMode("ACTION_BAR");
        notifyAction.setValueExpr(EditorExpr.string("hello"));
        addBlock(Category.ACTIONS, "notify", "本地提示与剪贴板", "纯本地显示 ActionBar、屏幕大/副标题，或写入系统剪贴板，不发给服务器。", notifyAction);

        EditorBlock playSound = new EditorBlock(null, BlockOp.PLAY_SOUND);
        playSound.setActionMode("XP_ORB");
        playSound.setVolumeExpr(EditorExpr.number(1));
        playSound.setPitchExpr(EditorExpr.number(1));
        addBlock(Category.ACTIONS, "play sound", "播放本地提示音", "纯本地播放原版提醒音效，可自定义音量与音调。", playSound);

        EditorBlock clientAction = new EditorBlock(null, BlockOp.CLIENT_ACTION);
        clientAction.setActionMode("SCREENSHOT");
        addBlock(Category.ACTIONS, "client", "客户端辅助动作", "保存游戏截图、关闭当前打开的界面或清空屏幕标题。", clientAction);

        // 7. Baritone 联动指令（检测到安装 Baritone 后自动解锁，否则置灰禁用）
        EditorBlock bGoto = new EditorBlock(null, BlockOp.BARITONE_GOTO);
        bGoto.setActionMode("GOTO_XYZ");
        bGoto.setTargetPosExpr(makeZeroVec3());
        addBaritoneBlock(Category.ACTIONS, "baritone goto", "Baritone 寻路/鞘翅前往", "异步调用 Baritone 寻路或三界通用鞘翅自动飞往目标坐标（鞘翅模式自动先设 #goal 再启动 #elytra）。", bGoto);

        EditorBlock bMine = new EditorBlock(null, BlockOp.BARITONE_MINE);
        bMine.setActionMode("MINE");
        EditorExpr defaultOre = EditorExpr.string("minecraft:diamond_ore");
        bMine.setItemIdExpr(defaultOre);
        bMine.getArgs().add(defaultOre);
        bMine.setCountExpr(EditorExpr.number(-1));
        addBaritoneBlock(Category.ACTIONS, "baritone mine", "Baritone 挖掘/前往方块", "自动寻矿挖掘或前往目标方块旁；点击 (+) 可添加多个目标方块（每个槽均支持中文搜索），数量 -1 为不限。", bMine);

        EditorBlock bTask = new EditorBlock(null, BlockOp.BARITONE_TASK);
        bTask.setActionMode("STOP");
        addBaritoneBlock(Category.ACTIONS, "baritone task", "Baritone 任务控制", "停止、暂停、恢复任务，或启动地表/主轴/探索/耕种/矿道等模式。", bTask);

        EditorBlock bFollow = new EditorBlock(null, BlockOp.BARITONE_FOLLOW);
        bFollow.setActionMode("PLAYER");
        bFollow.setValueExpr(EditorExpr.string(""));
        addBaritoneBlock(Category.ACTIONS, "baritone follow", "Baritone 追踪实体", "持续跟随指定玩家、指定生物类型，或附近所有玩家/实体。", bFollow);
    }

    private void registerVariableDefaults(List<VariableDef> variables) {
        List<PaletteEntry> vars = entriesByCategory.get(Category.VARIABLES);
        vars.clear();

        EditorBlock setVar = new EditorBlock(null, BlockOp.SET_VAR);
        setVar.setVarName("");
        setVar.setValueExpr(EditorExpr.number(0));
        addBlock(
                Category.VARIABLES,
                "set var",
                "设置变量值",
                "将脚本共享变量或自定义块局部变量设为指定表达式的值。",
                setVar
        );

        EditorBlock changeVar = new EditorBlock(null, BlockOp.CHANGE_VAR);
        changeVar.setVarName("");
        changeVar.setValueExpr(EditorExpr.number(1));
        addBlock(
                Category.VARIABLES,
                "change var",
                "增减数值变量",
                "在指定变量当前数值基础上增加或减少一个数值（可填负数）。",
                changeVar
        );

        if (variables != null) {
            for (VariableDef v : variables) {
                if (v.getType() == ValueType.LIST) {
                    continue;
                }
                addDynamicVarExpr(
                        Category.VARIABLES,
                        v.getName(),
                        false,
                        "变量 " + v.getName(),
                        "读取变量「" + v.getName() + "」的当前值，可拖入参数槽；点击左侧铅笔图标或右键可重命名或删除。"
                );
            }
        }
    }

    private void registerListDefaults(List<VariableDef> variables) {
        List<PaletteEntry> lists = entriesByCategory.get(Category.LISTS);
        lists.clear();

        EditorBlock listAppend = new EditorBlock(null, BlockOp.LIST_APPEND);
        listAppend.setVarName("");
        listAppend.setValueExpr(EditorExpr.number(0));
        addBlock(
                Category.LISTS,
                "append to list",
                "列表末尾追加",
                "向定长列表末尾添加元素；超出容量（默认 1024）时按 FIFO 自动淘汰最早一项。",
                listAppend
        );

        EditorBlock listSet = new EditorBlock(null, BlockOp.LIST_SET);
        listSet.setVarName("");
        listSet.setIndexExpr(EditorExpr.number(0));
        listSet.setValueExpr(EditorExpr.number(0));
        addBlock(
                Category.LISTS,
                "set list item",
                "修改列表指定索引",
                "将列表中指定下标（从 0 开始）的元素替换为新值。",
                listSet
        );

        EditorBlock listRemove = new EditorBlock(null, BlockOp.LIST_REMOVE);
        listRemove.setVarName("");
        listRemove.setIndexExpr(EditorExpr.number(0));
        addBlock(
                Category.LISTS,
                "remove list item",
                "删除列表指定项",
                "移除列表中指定下标的元素。",
                listRemove
        );

        EditorBlock listClear = new EditorBlock(null, BlockOp.LIST_CLEAR);
        listClear.setVarName("");
        addBlock(
                Category.LISTS,
                "clear list",
                "清空列表",
                "移除指定列表中的所有元素。",
                listClear
        );

        EditorExpr listLen = new EditorExpr(ExprOp.LIST_LENGTH);
        listLen.setName("");
        addExpr(
                Category.LISTS,
                "len of list",
                "读取列表长度",
                "返回指定列表当前包含的元素数量。",
                listLen
        );

        EditorExpr listGet = new EditorExpr(ExprOp.LIST_GET);
        listGet.setName("");
        listGet.setIndexExpr(EditorExpr.number(0));
        addExpr(
                Category.LISTS,
                "item [ ] of list",
                "读取列表元素",
                "读取列表中指定下标处的元素值。",
                listGet
        );

        if (variables != null) {
            for (VariableDef v : variables) {
                if (v.getType() != ValueType.LIST) {
                    continue;
                }
                addDynamicVarExpr(
                        Category.LISTS,
                        v.getName(),
                        true,
                        "列表 " + v.getName(),
                        "引用列表「" + v.getName() + "」，可拖入列表槽位；点击左侧铅笔图标或右键可重命名或删除。"
                );
            }
        }
    }

    public void syncDocumentVariables(List<VariableDef> variables) {
        List<VariableDef> safe = variables == null ? Collections.<VariableDef>emptyList() : variables;
        registerVariableDefaults(safe);
        registerListDefaults(safe);
    }

    public void setCustomBlockNames(List<String> customNames) {
        List<CustomBlockDef> defs = new ArrayList<CustomBlockDef>();
        if (customNames != null) {
            for (String name : customNames) {
                if (name == null || name.trim().isEmpty()) {
                    continue;
                }
                String clean = name.trim();
                defs.add(new CustomBlockDef(
                        clean,
                        Collections.<CustomBlockParam>emptyList(),
                        Collections.<com.macroblocks.core.ir.BlockNode>emptyList()
                ));
            }
        }
        setCustomBlocks(defs);
    }

    public void setCustomBlocks(List<CustomBlockDef> defs) {
        List<PaletteEntry> customEntries = entriesByCategory.get(Category.CUSTOM);
        customEntries.clear();
        if (defs != null) {
            for (CustomBlockDef def : defs) {
                if (def == null || def.getName() == null || def.getName().trim().isEmpty()) {
                    continue;
                }
                String clean = def.getName().trim();
                EditorBlock call = new EditorBlock(null, BlockOp.CALL_CUSTOM);
                call.setCustomBlockName(clean);
                int paramCount = 0;
                for (CustomBlockPart part : def.getSignatureParts()) {
                    if (part.getKind() == CustomBlockPart.Kind.PARAM) {
                        call.getArgs().add(EditorExpr.number(0));
                        paramCount++;
                    }
                }
                String desc = "调用自定义指令“" + clean + "”"
                        + (paramCount > 0 ? "（含 " + paramCount + " 个参数槽）" : "（无参数）")
                        + "；导出脚本时会自动内联其完整定义。";
                addBlock(
                        Category.CUSTOM,
                        "call " + clean,
                        "自定义指令: " + clean,
                        desc,
                        call
                );
            }
        }
        addBlock(
                Category.CUSTOM,
                "return",
                "从自定义指令返回",
                "提前结束当前自定义指令的执行并返回调用处（最大递归深度 64 层）。",
                new EditorBlock(null, BlockOp.RETURN)
        );
    }

    private static EditorExpr binaryExpr(ExprOp op, EditorExpr left, EditorExpr right) {
        EditorExpr e = new EditorExpr(op);
        e.setLeft(left);
        e.setRight(right);
        return e;
    }

    private void addThread(Category cat, String label, String zhTitle, String zhDesc, int color, TriggerType triggerType) {
        EditorThread t = new EditorThread(0.0, 0.0, null, label, triggerType);
        entriesByCategory.get(cat).add(new PaletteEntry(
                cat, EntryKind.THREAD_HAT, label, zhTitle, zhDesc, color, t, null, null, null, false));
    }

    private void addBlock(Category cat, String label, String zhTitle, String zhDesc, EditorBlock block) {
        entriesByCategory.get(cat).add(new PaletteEntry(
                cat, EntryKind.BLOCK, label, zhTitle, zhDesc, block.getCategoryColor(), null, block, null, null, false));
    }

    private void addExpr(Category cat, String label, String zhTitle, String zhDesc, EditorExpr expr) {
        entriesByCategory.get(cat).add(new PaletteEntry(
                cat, EntryKind.EXPR, label, zhTitle, zhDesc, expr.getCategoryColor(), null, null, expr, null, false));
    }

    private void addBaritoneBlock(Category cat, String label, String zhTitle, String zhDesc, EditorBlock block) {
        entriesByCategory.get(cat).add(new PaletteEntry(
                cat, EntryKind.BLOCK, label, zhTitle, zhDesc, block.getCategoryColor(), null, block, null, null, false, true));
    }

    private void addBaritoneExpr(Category cat, String label, String zhTitle, String zhDesc, EditorExpr expr) {
        entriesByCategory.get(cat).add(new PaletteEntry(
                cat, EntryKind.EXPR, label, zhTitle, zhDesc, expr.getCategoryColor(), null, null, expr, null, false, true));
    }

    private void addDynamicVarExpr(Category cat, String varName, boolean isList, String zhTitle, String zhDesc) {
        EditorExpr expr = EditorExpr.getVar(varName);
        entriesByCategory.get(cat).add(new PaletteEntry(
                cat, EntryKind.EXPR, varName, zhTitle, zhDesc, expr.getCategoryColor(), null, null, expr, varName, isList));
    }

    public Category getSelectedCategory() {
        return selectedCategory;
    }

    public void setSelectedCategory(Category selectedCategory) {
        if (selectedCategory != null && this.selectedCategory != selectedCategory) {
            this.selectedCategory = selectedCategory;
            this.scrollOffset = 0;
        }
    }

    public List<PaletteEntry> getEntriesForSelectedCategory() {
        return Collections.unmodifiableList(entriesByCategory.get(selectedCategory));
    }

    public int getScrollOffset() {
        return scrollOffset;
    }

    public void scroll(int delta, int visibleHeight, int itemStride) {
        int totalHeight = getEntriesForSelectedCategory().size() * itemStride;
        scrollByContentHeight(delta, visibleHeight, totalHeight);
    }

    public void scrollByContentHeight(int delta, int visibleHeight, int totalContentHeight) {
        int maxScroll = Math.max(0, totalContentHeight - Math.max(0, visibleHeight));
        scrollOffset = Math.max(0, Math.min(maxScroll, scrollOffset + delta));
    }

    /**
     * Cross-category bilingual search covering both base instructions (Highlight 1)
     * and pre-selected InfoCatalog / ActionCatalog dropdown sub-options (Highlight 2).
     */
    public List<PaletteEntry> searchEntries(String rawQuery) {
        if (rawQuery == null) {
            return Collections.emptyList();
        }
        String trimmed = rawQuery.trim().toLowerCase(java.util.Locale.ROOT);
        if (trimmed.isEmpty()) {
            return Collections.emptyList();
        }
        String[] tokens = trimmed.split("\\s+");
        List<SearchMatch> matches = new ArrayList<SearchMatch>();
        java.util.Set<String> seenKeys = new java.util.HashSet<String>();

        for (Category cat : Category.values()) {
            List<PaletteEntry> list = entriesByCategory.get(cat);
            if (list == null) {
                continue;
            }
            for (PaletteEntry base : list) {
                int baseScore = scoreMatch(tokens, base.getLabel(), base.getZhTitle(), base.getZhDescription(), cat.zhLabel);
                if (baseScore > 0) {
                    String dedupKey = buildSearchDedupKey(base);
                    if (seenKeys.add(dedupKey)) {
                        matches.add(new SearchMatch(base, baseScore + 10));
                    }
                }

                // Expand dropdown sub-options for EXPR (InfoCatalog: MATH_UNARY, VEC3_*, INFO_*)
                if (base.getKind() == EntryKind.EXPR && base.getExprPrototype() != null) {
                    ExprOp eop = base.getExprPrototype().getOp();
                    for (com.macroblocks.core.ir.InfoCatalog.Option opt : com.macroblocks.core.ir.InfoCatalog.getPrimaryOptions(eop)) {
                        int s = scoreMatch(tokens, opt.key + " " + base.getLabel(), base.getZhTitle() + " " + opt.label, opt.zhDescription, cat.zhLabel);
                        if (s > 0) {
                            EditorExpr copy = base.getExprPrototype().deepCopy();
                            copy.setInfoProp(opt.key);
                            PaletteEntry sub = new PaletteEntry(
                                    cat,
                                    EntryKind.EXPR,
                                    base.getLabel() + " " + opt.label,
                                    base.getZhTitle() + " · " + opt.label,
                                    opt.zhDescription,
                                    copy.getCategoryColor(),
                                    null,
                                    null,
                                    copy,
                                    null,
                                    false,
                                    base.isRequiresBaritone()
                            );
                            if (seenKeys.add(buildSearchDedupKey(sub))) {
                                matches.add(new SearchMatch(sub, s + (s >= 20 ? 5 : 0)));
                            }
                        }
                    }
                    for (com.macroblocks.core.ir.InfoCatalog.Option opt : com.macroblocks.core.ir.InfoCatalog.getSecondaryOptions(eop)) {
                        int s = scoreMatch(tokens, opt.key + " " + base.getLabel(), base.getZhTitle() + " " + opt.label, opt.zhDescription, cat.zhLabel);
                        if (s > 0) {
                            EditorExpr copy = base.getExprPrototype().deepCopy();
                            copy.setInfoTarget(opt.key);
                            PaletteEntry sub = new PaletteEntry(
                                    cat,
                                    EntryKind.EXPR,
                                    base.getLabel() + " " + opt.label,
                                    base.getZhTitle() + " · " + opt.label,
                                    opt.zhDescription,
                                    copy.getCategoryColor(),
                                    null,
                                    null,
                                    copy,
                                    null,
                                    false,
                                    base.isRequiresBaritone()
                            );
                            if (seenKeys.add(buildSearchDedupKey(sub))) {
                                matches.add(new SearchMatch(sub, s));
                            }
                        }
                    }
                }

                // Expand dropdown sub-options for BLOCK (ActionCatalog: KEY_ACTION, INTERACT_BLOCK, CHAT_ACTION, BARITONE_*, etc.)
                if (base.getKind() == EntryKind.BLOCK && base.getBlockPrototype() != null) {
                    BlockOp bop = base.getBlockPrototype().getOp();
                    for (com.macroblocks.core.ir.InfoCatalog.Option opt : com.macroblocks.core.ir.ActionCatalog.getPrimaryOptions(bop)) {
                        int s = scoreMatch(tokens, opt.key + " " + base.getLabel(), base.getZhTitle() + " " + opt.label, opt.zhDescription, cat.zhLabel);
                        if (s > 0) {
                            EditorBlock copy = base.getBlockPrototype().deepCopy(false);
                            copy.setActionMode(opt.key);
                            PaletteEntry sub = new PaletteEntry(
                                    cat,
                                    EntryKind.BLOCK,
                                    base.getLabel() + " " + opt.label,
                                    base.getZhTitle() + " · " + opt.label,
                                    opt.zhDescription,
                                    copy.getCategoryColor(),
                                    null,
                                    copy,
                                    null,
                                    null,
                                    false,
                                    base.isRequiresBaritone()
                            );
                            if (seenKeys.add(buildSearchDedupKey(sub))) {
                                matches.add(new SearchMatch(sub, s + (s >= 20 ? 5 : 0)));
                            }
                        }
                    }
                    for (com.macroblocks.core.ir.InfoCatalog.Option opt : com.macroblocks.core.ir.ActionCatalog.getSecondaryOptions(bop)) {
                        int s = scoreMatch(tokens, opt.key + " " + base.getLabel(), base.getZhTitle() + " " + opt.label, opt.zhDescription, cat.zhLabel);
                        if (s > 0) {
                            EditorBlock copy = base.getBlockPrototype().deepCopy(false);
                            copy.setActionTarget(opt.key);
                            PaletteEntry sub = new PaletteEntry(
                                    cat,
                                    EntryKind.BLOCK,
                                    base.getLabel() + " " + opt.label,
                                    base.getZhTitle() + " · " + opt.label,
                                    opt.zhDescription,
                                    copy.getCategoryColor(),
                                    null,
                                    copy,
                                    null,
                                    null,
                                    false,
                                    base.isRequiresBaritone()
                            );
                            if (seenKeys.add(buildSearchDedupKey(sub))) {
                                matches.add(new SearchMatch(sub, s + (s >= 20 ? 6 : 0)));
                            }
                        }
                    }
                }
            }
        }

        java.util.Collections.sort(matches, new java.util.Comparator<SearchMatch>() {
            @Override
            public int compare(SearchMatch a, SearchMatch b) {
                return Integer.compare(b.score, a.score);
            }
        });
        int limit = Math.min(40, matches.size());
        List<PaletteEntry> result = new ArrayList<PaletteEntry>(limit);
        for (int i = 0; i < limit; i++) {
            result.add(matches.get(i).entry);
        }
        return result;
    }

    private static final class SearchMatch {
        final PaletteEntry entry;
        final int score;

        SearchMatch(PaletteEntry entry, int score) {
            this.entry = entry;
            this.score = score;
        }
    }

    private static int scoreMatch(String[] tokens, String en, String title, String desc, String catLabel) {
        String enL = en == null ? "" : en.toLowerCase(java.util.Locale.ROOT);
        String tiL = title == null ? "" : title.toLowerCase(java.util.Locale.ROOT);
        String deL = desc == null ? "" : desc.toLowerCase(java.util.Locale.ROOT);
        String caL = catLabel == null ? "" : catLabel.toLowerCase(java.util.Locale.ROOT);
        String all = enL + " " + tiL + " " + deL + " " + caL;
        int score = 0;
        for (String tok : tokens) {
            if (tok.isEmpty()) {
                continue;
            }
            if (!all.contains(tok)) {
                return 0;
            }
            if (enL.equals(tok) || tiL.equals(tok)) {
                score += 40;
            } else if (tiL.contains(tok)) {
                score += 25;
            } else if (enL.contains(tok)) {
                score += 20;
            } else if (caL.contains(tok)) {
                score += 8;
            } else {
                score += 5;
            }
        }
        return score;
    }

    private static String buildSearchDedupKey(PaletteEntry e) {
        if (e.getKind() == EntryKind.EXPR && e.getExprPrototype() != null) {
            EditorExpr ex = e.getExprPrototype();
            return "E|" + ex.getOp() + "|" + safeStr(ex.getInfoProp()) + "|" + safeStr(ex.getInfoTarget()) + "|" + safeStr(e.getDynamicVarName());
        }
        if (e.getKind() == EntryKind.BLOCK && e.getBlockPrototype() != null) {
            EditorBlock bl = e.getBlockPrototype();
            return "B|" + bl.getOp() + "|" + safeStr(bl.getActionMode()) + "|" + safeStr(bl.getActionTarget()) + "|" + safeStr(bl.getCustomBlockName());
        }
        return "T|" + e.getKind() + "|" + safeStr(e.getLabel());
    }

    private static String safeStr(String s) {
        return s == null ? "" : s;
    }
}
