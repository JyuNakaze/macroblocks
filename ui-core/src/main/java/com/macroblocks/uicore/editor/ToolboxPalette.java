package com.macroblocks.uicore.editor;

import com.macroblocks.core.bridge.LogLevel;
import com.macroblocks.core.bridge.LogicalKey;
import com.macroblocks.core.ir.BlockOp;
import com.macroblocks.core.ir.ExprOp;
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
                "拖入画布创建新线程；点击帽子上的按钮可在热键(HOTKEY)、加载即运行(ON_SCRIPT_LOAD)、消息广播(ON_MESSAGE)和条件触发(ON_CONDITION)间切换。",
                0xFFD97706,
                TriggerType.HOTKEY
        );

        EditorBlock whileBlk = new EditorBlock(null, BlockOp.WHILE);
        whileBlk.setCondition(null);
        addBlock(
                Category.FLOW,
                "while < >",
                "条件循环",
                "当菱形条件为真时重复执行内部指令。开启 yield:ON 时每刻自动让出，防止死循环卡死。",
                whileBlk
        );

        EditorBlock repeatBlk = new EditorBlock(null, BlockOp.REPEAT);
        repeatBlk.setCountExpr(EditorExpr.number(5));
        addBlock(
                Category.FLOW,
                "repeat ( )",
                "固定次数循环",
                "按圆角数值指定的次数重复执行内部指令。开启 yield:ON 时每刻执行一轮。",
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
                "用局部变量 i 从起始值按步长递增或递减遍历至目标值；可从头部直接拖出 i 的引用胶囊在循环体内使用。",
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
                "yield",
                "主动让出本刻",
                "主动结束当前游戏刻执行，下一刻（1/20 秒后）从下一条指令继续。",
                new EditorBlock(null, BlockOp.YIELD)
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

        addExpr(Category.OPERATORS, "( ) + ( )", "加法运算", "计算左右两个数值之和。", binaryExpr(ExprOp.ADD, EditorExpr.number(0), EditorExpr.number(0)));
        addExpr(Category.OPERATORS, "( ) - ( )", "减法运算", "计算左侧减去右侧之差。", binaryExpr(ExprOp.SUB, EditorExpr.number(0), EditorExpr.number(0)));
        addExpr(Category.OPERATORS, "( ) * ( )", "乘法运算", "计算左右两数之积。", binaryExpr(ExprOp.MUL, EditorExpr.number(0), EditorExpr.number(0)));
        addExpr(Category.OPERATORS, "( ) / ( )", "除法运算", "计算左侧除以右侧（除数为 0 时返回 0）。", binaryExpr(ExprOp.DIV, EditorExpr.number(0), EditorExpr.number(0)));
        addExpr(Category.OPERATORS, "( ) % ( )", "取模求余", "计算整数除法的余数。", binaryExpr(ExprOp.MOD, EditorExpr.number(0), EditorExpr.number(0)));
        addExpr(Category.OPERATORS, "( ) ^ ( )", "乘方运算", "计算左侧底数的右侧次幂。", binaryExpr(ExprOp.POW, EditorExpr.number(0), EditorExpr.number(0)));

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

        addExpr(Category.OPERATORS, "join ( ) ( )", "字符串拼接", "将两个表达式转换为文本并拼接在一起。", binaryExpr(ExprOp.CONCAT, EditorExpr.string("a"), EditorExpr.string("b")));

        EditorExpr vecExpr = new EditorExpr(ExprOp.CONST_VEC3);
        vecExpr.setXExpr(EditorExpr.number(0));
        vecExpr.setYExpr(EditorExpr.number(0));
        vecExpr.setZExpr(EditorExpr.number(0));
        addExpr(Category.OPERATORS, "vec (x) (y) (z)", "构造三维向量", "按 X/Y/Z 坐标构造 Vector3 值。", vecExpr);
    }

    private void registerInformationDefaults() {
        List<PaletteEntry> info = entriesByCategory.get(Category.INFORMATION);
        info.clear();

        addExpr(Category.INFORMATION, "hunger", "玩家饥饿值", "返回玩家当前饥饿度（0 ~ 20，20 为满饥饿）。", new EditorExpr(ExprOp.GET_PLAYER_HUNGER));
        addExpr(Category.INFORMATION, "health", "玩家生命值", "返回玩家当前生命值（满血通常为 20.0）。", new EditorExpr(ExprOp.GET_PLAYER_HEALTH));
        addExpr(Category.INFORMATION, "player pos", "玩家坐标", "返回玩家当前三维世界坐标 (Vector3)。", new EditorExpr(ExprOp.GET_PLAYER_POS));
        addExpr(Category.INFORMATION, "yaw", "水平朝向", "返回玩家当前水平偏航角 Yaw（单位：度）。", new EditorExpr(ExprOp.GET_PLAYER_YAW));
        addExpr(Category.INFORMATION, "pitch", "俯仰视角", "返回玩家当前上下俯仰角 Pitch（-90 ~ +90）。", new EditorExpr(ExprOp.GET_PLAYER_PITCH));

        EditorExpr hotbarSlot = new EditorExpr(ExprOp.FIND_HOTBAR_SLOT);
        hotbarSlot.setItemIdExpr(EditorExpr.string("minecraft:cooked_beef"));
        addExpr(Category.INFORMATION, "hotbar slot", "搜索快捷栏物品格位", "在快捷栏 0~8 格查找指定物品，未找到返回 -1。", hotbarSlot);

        EditorExpr invSlot = new EditorExpr(ExprOp.FIND_INVENTORY_SLOT);
        invSlot.setItemIdExpr(EditorExpr.string("minecraft:torch"));
        addExpr(Category.INFORMATION, "inv slot", "搜索背包物品格位", "在玩家背包查找指定物品格位索引，未找到返回 -1。", invSlot);

        EditorExpr targetBlk = new EditorExpr(ExprOp.GET_TARGETED_BLOCK);
        targetBlk.setMaxDistanceExpr(EditorExpr.number(5));
        addExpr(Category.INFORMATION, "target block", "准星瞄准方块", "返回指定视距内准星指着的方块注册 ID。", targetBlk);

        EditorExpr keyDown = new EditorExpr(ExprOp.IS_KEY_DOWN);
        keyDown.setLogicalKey(LogicalKey.FORWARD);
        addExpr(Category.INFORMATION, "<key down>", "按键是否按下", "检测玩家真实按下的逻辑按键状态，点击按钮可切换按键。", keyDown);

        addExpr(Category.INFORMATION, "<gui open>", "界面是否打开", "当背包、箱子或聊天栏等 GUI 打开时返回真。", new EditorExpr(ExprOp.IS_GUI_OPEN));
        addExpr(Category.INFORMATION, "<focused>", "窗口是否聚焦", "当游戏窗口处于前台聚焦状态时返回真。", new EditorExpr(ExprOp.IS_WINDOW_FOCUSED));
    }

    private void registerActionsDefaults() {
        List<PaletteEntry> actions = entriesByCategory.get(Category.ACTIONS);
        actions.clear();

        EditorBlock keyHold = new EditorBlock(null, BlockOp.KEY_HOLD);
        keyHold.setLogicalKey(LogicalKey.FORWARD);
        keyHold.setTicksExpr(EditorExpr.number(1));
        addBlock(
                Category.ACTIONS,
                "hold key",
                "持续按住按键",
                "虚拟按住指定游戏键 N 刻（20 刻 = 1 秒）。玩家真实按键始终拥有最高优先级。",
                keyHold
        );

        EditorBlock keyPress = new EditorBlock(null, BlockOp.KEY_PRESS);
        keyPress.setLogicalKey(LogicalKey.JUMP);
        addBlock(
                Category.ACTIONS,
                "press key",
                "点按一次按键",
                "触发一次单刻虚拟按键点击并让出本刻，适合跳跃、攻击或交互。",
                keyPress
        );

        EditorBlock selItem = new EditorBlock(null, BlockOp.SELECT_ITEM);
        selItem.setItemIdExpr(EditorExpr.string("minecraft:cooked_beef"));
        addBlock(
                Category.ACTIONS,
                "select item",
                "按物品 ID 切换快捷栏",
                "在快捷栏（0~8 格）搜索并切换指定物品；若不存在则挂起并等待物品出现。",
                selItem
        );

        EditorBlock selSlot = new EditorBlock(null, BlockOp.SELECT_SLOT);
        selSlot.setSlotExpr(EditorExpr.number(0));
        addBlock(
                Category.ACTIONS,
                "select slot",
                "切换快捷栏格位",
                "直接切换当前快捷栏选中格位（0~8），高优先级线程优先。",
                selSlot
        );

        EditorBlock smoothLook = new EditorBlock(null, BlockOp.SMOOTH_LOOK);
        smoothLook.setYawExpr(EditorExpr.number(0));
        smoothLook.setPitchExpr(EditorExpr.number(0));
        smoothLook.setDurationTicksExpr(EditorExpr.number(10));
        addBlock(
                Category.ACTIONS,
                "smooth look",
                "平滑转向视角",
                "在指定刻数内平滑插值转向目标偏航角与俯仰角；玩家移动鼠标会立即接管。",
                smoothLook
        );

        EditorBlock sendChat = new EditorBlock(null, BlockOp.SEND_CHAT);
        sendChat.setValueExpr(EditorExpr.string("hello"));
        addBlock(
                Category.ACTIONS,
                "send chat",
                "发送聊天消息（敏感）",
                "向服务器发送公共聊天消息。导入外部脚本含此指令时会触发安全提示。",
                sendChat
        );

        EditorBlock runCmd = new EditorBlock(null, BlockOp.RUN_COMMAND);
        runCmd.setValueExpr(EditorExpr.string("/help"));
        addBlock(
                Category.ACTIONS,
                "run command",
                "执行命令（敏感）",
                "以玩家身份向服务器发送指令。导入外部脚本时将被安全扫描器重点拦截。",
                runCmd
        );

        EditorBlock dropItem = new EditorBlock(null, BlockOp.DROP_ITEM);
        dropItem.setItemIdExpr(EditorExpr.string("minecraft:cobblestone"));
        addBlock(
                Category.ACTIONS,
                "drop item",
                "丢弃指定物品（敏感）",
                "选中快捷栏指定物品后触发丢弃操作；外部脚本含此指令时会触发安全提示。",
                dropItem
        );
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
        List<PaletteEntry> customEntries = entriesByCategory.get(Category.CUSTOM);
        customEntries.clear();
        if (customNames != null) {
            for (String name : customNames) {
                if (name == null || name.trim().isEmpty()) {
                    continue;
                }
                String clean = name.trim();
                EditorBlock call = new EditorBlock(null, BlockOp.CALL_CUSTOM);
                call.setCustomBlockName(clean);
                addBlock(
                        Category.CUSTOM,
                        "call " + clean,
                        "调用自定义指令: " + clean,
                        "调用已封装的可复用指令“" + clean + "”，导出脚本时会自动内联其完整定义。",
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
}
