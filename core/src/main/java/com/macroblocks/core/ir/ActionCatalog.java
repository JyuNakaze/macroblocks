package com.macroblocks.core.ir;

import com.macroblocks.core.bridge.LogicalKey;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Pure Java 8 central catalog of aggregated Action instructions and their dropdown options.
 */
public final class ActionCatalog {

    private static final List<InfoCatalog.Option> LOGICAL_KEY_ZH_OPTIONS = opts(
            new InfoCatalog.Option(LogicalKey.FORWARD.name(), "前进", "控制角色向前移动。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option(LogicalKey.BACK.name(), "后退", "控制角色向后移动。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option(LogicalKey.LEFT.name(), "左移", "控制角色向左平移。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option(LogicalKey.RIGHT.name(), "右移", "控制角色向右平移。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option(LogicalKey.JUMP.name(), "跳跃", "触发跳跃动作。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option(LogicalKey.SNEAK.name(), "潜行", "按住或切换潜行姿态。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option(LogicalKey.SPRINT.name(), "疾跑", "触发疾跑加速。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option(LogicalKey.ATTACK.name(), "破坏/攻击", "左键挖掘方块或攻击实体。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option(LogicalKey.USE.name(), "使用/交互", "右键使用物品、进食或交互方块。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option(LogicalKey.DROP.name(), "丢弃", "丢弃当前手持物品。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option(LogicalKey.SWAP_OFFHAND.name(), "副手交换", "交换主手与副手物品。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option(LogicalKey.PICK_ITEM.name(), "选取方块", "中键吸取准星对准的方块。", InfoCatalog.BadgeKind.ENUM)
    );

    private static final List<InfoCatalog.Option> SLOT_REGION_OPTIONS = opts(
            new InfoCatalog.Option("PLAYER", "背包", "玩家自身槽位（固定 0~8 快捷栏，9~35 主背包，36~39 护甲，40 副手）。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option("CONTAINER", "容器", "当前已打开容器自身槽位（从 0 开始，如小箱子 0~26，大箱子 0~53）。", InfoCatalog.BadgeKind.ENUM)
    );

    private static final List<InfoCatalog.Option> ENTITY_CATEGORY_OPTIONS = opts(
            new InfoCatalog.Option("HOSTILE", "敌对怪物", "筛选敌对怪物（Enemy）。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option("ANY", "任意实体", "除自身外的任意已同步实体。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option("PASSIVE", "友好生物", "筛选动物、村民与水生生物等友好实体。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option("PLAYER", "玩家", "筛选其他玩家。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option("ITEM", "掉落物", "筛选地面掉落物实体。", InfoCatalog.BadgeKind.ENUM),
            new InfoCatalog.Option("PROJECTILE", "投射物", "筛选箭矢、火球、药水等投射物。", InfoCatalog.BadgeKind.ENUM)
    );

    private static final Map<BlockOp, List<InfoCatalog.Option>> PRIMARY_OPTIONS =
            new EnumMap<BlockOp, List<InfoCatalog.Option>>(BlockOp.class);
    private static final Map<BlockOp, List<InfoCatalog.Option>> SECONDARY_OPTIONS =
            new EnumMap<BlockOp, List<InfoCatalog.Option>>(BlockOp.class);

    static {
        PRIMARY_OPTIONS.put(BlockOp.KEY_ACTION, opts(
                new InfoCatalog.Option("PRESS", "点按一次", "单刻触发一次逻辑键并让出本刻。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("DOWN", "按下保持", "非阻塞持续按住该逻辑键，直到执行松开或释放全部。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("UP", "松开按键", "释放当前线程保持的指定逻辑键。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("RELEASE_ALL", "释放全部键", "释放当前线程保持的全部逻辑键。", InfoCatalog.BadgeKind.ENUM)
        ));

        PRIMARY_OPTIONS.put(BlockOp.RAW_KEY, opts(
                new InfoCatalog.Option("TAP", "点按", "按顺序按下组合键后立即逆序松开（优先级低于逻辑动作）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("DOWN", "按下保持", "按住录制好的单键或组合键，直到松开或释放全部。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("UP", "松开", "按逆序释放录制好的单键或组合键。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("RELEASE_ALL", "释放全部物理键", "立即释放所有模拟按住的物理键与鼠标键。", InfoCatalog.BadgeKind.ENUM)
        ));

        SECONDARY_OPTIONS.put(BlockOp.MOUSE_ACTION, opts(
                new InfoCatalog.Option("LEFT", "左键", "模拟鼠标左键。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("RIGHT", "右键", "模拟鼠标右键。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("MIDDLE", "中键", "模拟鼠标中键。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("SCROLL_UP", "滚轮上滚", "模拟鼠标滚轮向上滚动一格。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("SCROLL_DOWN", "滚轮下滚", "模拟鼠标滚轮向下滚动一格。", InfoCatalog.BadgeKind.ENUM)
        ));
        PRIMARY_OPTIONS.put(BlockOp.MOUSE_ACTION, opts(
                new InfoCatalog.Option("CLICK", "点击一次", "执行一次点击或单格滚动。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("DOWN", "按下保持", "持续按住指定鼠标按键（滚轮项等效为滚动一次）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("UP", "松开", "松开指定鼠标按键。", InfoCatalog.BadgeKind.ENUM)
        ));

        PRIMARY_OPTIONS.put(BlockOp.MOUSE_MOVE, opts(
                new InfoCatalog.Option("RELATIVE", "相对偏移", "在游戏内按像素偏移视角/光标位置（转向期间让位于平滑视角）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("ABSOLUTE", "界面绝对坐标", "在打开的界面内将光标移动到指定窗口像素坐标。", InfoCatalog.BadgeKind.ENUM)
        ));

        PRIMARY_OPTIONS.put(BlockOp.LOOK_ACTION, opts(
                new InfoCatalog.Option("ABSOLUTE", "绝对转向", "按最短水平弧平滑转向目标 Yaw/Pitch（Pitch 钳位在 -90~90）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("RELATIVE", "相对偏移", "在当前朝向上连续累加 ΔYaw/ΔPitch（Pitch 自动钳位在 -90~90）。", InfoCatalog.BadgeKind.ENUM)
        ));

        PRIMARY_OPTIONS.put(BlockOp.CAMERA_VIEW, opts(
                new InfoCatalog.Option("FIRST_PERSON", "第一人称", "切换到第一人称视角。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("THIRD_PERSON_BACK", "第三人称(背)", "切换到第三人称背面视角。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("THIRD_PERSON_FRONT", "第三人称(前)", "切换到第三人称正面视角。", InfoCatalog.BadgeKind.ENUM)
        ));

        PRIMARY_OPTIONS.put(BlockOp.HAND_ACTION, opts(
                new InfoCatalog.Option("USE_MAIN", "使用主手物品", "触发一次主手物品使用（如放烟花、扔珍珠、举盾）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("USE_OFF", "使用副手物品", "触发一次副手物品使用。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("STOP_USE", "停止使用物品", "主动松开正在使用的物品（如松弓、放下盾牌）。", InfoCatalog.BadgeKind.ENUM)
        ));

        SECONDARY_OPTIONS.put(BlockOp.INTERACT_BLOCK, opts(
                new InfoCatalog.Option("INTERACT", "右键交互", "对触及范围内的目标方块执行主手右键交互（开箱、按按钮、拉拉杆）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("PLACE_MAIN", "主手放置", "使用主手在目标坐标放置方块（目标为空气时自动借助相邻支撑面放置）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("PLACE_OFF", "副手放置", "使用副手在目标坐标放置方块（目标为空气时自动借助相邻支撑面放置）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("BREAK", "破坏方块", "持续挖掘目标方块直至破坏（遇不可破坏或超出触及距离时安全跳过）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("PUNCH", "敲击一次", "对目标方块执行单刻左键挖掘，适合配合循环自定义中断条件。", InfoCatalog.BadgeKind.ENUM)
        ));
        PRIMARY_OPTIONS.put(BlockOp.INTERACT_BLOCK, opts(
                new InfoCatalog.Option("AUTO", "自动最近面", "自动选择最朝向玩家的方块表面执行右键交互。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("UP", "顶面 UP", "点击方块顶面（+Y）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("DOWN", "底面 DOWN", "点击方块底面（-Y）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("NORTH", "北面 NORTH", "点击方块北面（-Z）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("SOUTH", "南面 SOUTH", "点击方块南面（+Z）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("EAST", "东面 EAST", "点击方块东面（+X）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("WEST", "西面 WEST", "点击方块西面（-X）。", InfoCatalog.BadgeKind.ENUM)
        ));

        SECONDARY_OPTIONS.put(BlockOp.INTERACT_ENTITY, ENTITY_CATEGORY_OPTIONS);
        PRIMARY_OPTIONS.put(BlockOp.INTERACT_ENTITY, opts(
                new InfoCatalog.Option("ATTACK", "攻击", "对范围内最近匹配实体执行左键攻击（受原版触及距离校验）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("INTERACT_MAIN", "主手交互", "使用主手对最近匹配实体执行右键交互。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("INTERACT_OFF", "副手交互", "使用副手对最近匹配实体执行右键交互。", InfoCatalog.BadgeKind.ENUM)
        ));

        PRIMARY_OPTIONS.put(BlockOp.CHAT_ACTION, opts(
                new InfoCatalog.Option("SEND_CHAT", "发送聊天", "向服务器发送公共聊天消息（敏感动作）。", InfoCatalog.BadgeKind.STRING),
                new InfoCatalog.Option("RUN_COMMAND", "执行命令", "以玩家身份执行斜杠命令（高危敏感动作）。", InfoCatalog.BadgeKind.STRING)
        ));

        PRIMARY_OPTIONS.put(BlockOp.SESSION_ACTION, opts(
                new InfoCatalog.Option("DISCONNECT", "断开服务器连接", "主动断开当前服务器连接（敏感动作，可用于残血下线）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("RESPAWN", "触发死亡重生", "在死亡界面触发玩家重生。", InfoCatalog.BadgeKind.ENUM)
        ));

        PRIMARY_OPTIONS.put(BlockOp.NOTIFY_ACTION, opts(
                new InfoCatalog.Option("ACTION_BAR", "ActionBar提示", "在快捷栏上方显示本地提示文本，不发送给服务器。", InfoCatalog.BadgeKind.STRING),
                new InfoCatalog.Option("TITLE", "屏幕大标题", "在屏幕中央显示本地 Title 大标题。", InfoCatalog.BadgeKind.STRING),
                new InfoCatalog.Option("SUBTITLE", "屏幕副标题", "在屏幕中央下方显示本地 Subtitle 副标题。", InfoCatalog.BadgeKind.STRING),
                new InfoCatalog.Option("CLIPBOARD", "复制到剪贴板", "将文本写入系统剪贴板。", InfoCatalog.BadgeKind.STRING)
        ));

        PRIMARY_OPTIONS.put(BlockOp.PLAY_SOUND, opts(
                new InfoCatalog.Option("XP_ORB", "经验叮声", "播放经验球拾取音效。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("LEVEL_UP", "升级音效", "播放等级提升音效。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("UI_CLICK", "按钮点击", "播放界面按钮点击音效。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("ANVIL", "铁砧敲击", "播放铁砧落地警示音效。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("ARROW_HIT", "箭矢命中", "播放箭矢命中提示音。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("SHIELD_BLOCK", "护盾格挡", "播放护盾格挡音效。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("BELL", "警报铃声", "播放钟声提醒。", InfoCatalog.BadgeKind.ENUM)
        ));

        PRIMARY_OPTIONS.put(BlockOp.CLIENT_ACTION, opts(
                new InfoCatalog.Option("SCREENSHOT", "保存游戏截图", "调用原版截图功能保存当前画面。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("CLOSE_SCREEN", "关闭当前界面", "关闭当前打开的背包、箱子或容器界面。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("CLEAR_TITLES", "清空本地标题", "清除屏幕上的 Title 与 Subtitle 文本。", InfoCatalog.BadgeKind.ENUM)
        ));

        PRIMARY_OPTIONS.put(BlockOp.BARITONE_GOTO, opts(
                new InfoCatalog.Option("GOTO_XYZ", "走到三维坐标", "调用 Baritone #goto x y z 寻路至指定三维坐标。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("GOTO_XZ", "走到水平坐标", "调用 Baritone #goto x z 寻路至指定水平坐标。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("EXPLORE_XZ", "探索目标区", "调用 Baritone #explore x z 向指定区域探索。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("ELYTRA_XYZ", "鞘翅飞往三维坐标", "三界通用：先执行 #goal x y z 再调用 #elytra 自动鞘翅飞行（需穿戴鞘翅并备有烟花）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("ELYTRA_XZ", "鞘翅飞往水平坐标", "三界通用：先执行 #goal x z（自动选择飞行高度）再调用 #elytra 启动鞘翅飞行。", InfoCatalog.BadgeKind.ENUM)
        ));

        PRIMARY_OPTIONS.put(BlockOp.BARITONE_MINE, opts(
                new InfoCatalog.Option("MINE", "自动挖掘", "调用 Baritone #mine [数量] <方块ID> 自动寻矿挖掘（数量 -1 为不限）。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("GOTO_BLOCK", "走到方块旁", "调用 Baritone #goto <方块ID> 仅寻路前往目标方块旁。", InfoCatalog.BadgeKind.ENUM)
        ));

        PRIMARY_OPTIONS.put(BlockOp.BARITONE_TASK, opts(
                new InfoCatalog.Option("STOP", "停止全部任务", "调用 Baritone cancelEverything() 立即终止全部任务。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("PAUSE", "暂停任务", "调用 Baritone #pause 暂停当前任务并保留目标。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("RESUME", "恢复任务", "调用 Baritone #resume 继续先前暂停的任务。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("SURFACE", "返回地表", "调用 Baritone #surface 寻路返回地表天空下方。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("AXIS", "前往主轴", "调用 Baritone #axis 寻路前往最近的世界主轴。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("EXPLORE", "自动探索", "调用 Baritone #explore 从当前位置向外探索未加载区域。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("FARM", "自动耕种", "调用 Baritone #farm 自动收割并补种附近成熟作物。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("TUNNEL", "直线挖矿道", "调用 Baritone #tunnel 沿当前朝向直线挖掘矿道。", InfoCatalog.BadgeKind.ENUM)
        ));

        PRIMARY_OPTIONS.put(BlockOp.BARITONE_FOLLOW, opts(
                new InfoCatalog.Option("PLAYER", "追踪指定玩家", "调用 Baritone #follow player <名称> 跟随指定玩家。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("ENTITY", "追踪指定生物类型", "调用 Baritone #follow entity <类型> 跟随指定实体类型。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("PLAYERS", "追踪所有玩家", "调用 Baritone #follow players 持续跟随附近玩家。", InfoCatalog.BadgeKind.ENUM),
                new InfoCatalog.Option("ENTITIES", "追踪所有实体", "调用 Baritone #follow entities 持续跟随附近实体。", InfoCatalog.BadgeKind.ENUM)
        ));
    }

    private ActionCatalog() {
    }

    private static List<InfoCatalog.Option> opts(InfoCatalog.Option... items) {
        return Collections.unmodifiableList(Arrays.asList(items));
    }

    public static List<InfoCatalog.Option> logicalKeyZhOptions() {
        return LOGICAL_KEY_ZH_OPTIONS;
    }

    public static List<InfoCatalog.Option> slotRegionOptions() {
        return SLOT_REGION_OPTIONS;
    }

    public static List<InfoCatalog.Option> entityCategoryOptions() {
        return ENTITY_CATEGORY_OPTIONS;
    }

    public static List<InfoCatalog.Option> getPrimaryOptions(BlockOp op) {
        if (op == null) {
            return Collections.emptyList();
        }
        List<InfoCatalog.Option> list = PRIMARY_OPTIONS.get(op);
        return list == null ? Collections.<InfoCatalog.Option>emptyList() : list;
    }

    public static List<InfoCatalog.Option> getSecondaryOptions(BlockOp op) {
        if (op == null) {
            return Collections.emptyList();
        }
        List<InfoCatalog.Option> list = SECONDARY_OPTIONS.get(op);
        return list == null ? Collections.<InfoCatalog.Option>emptyList() : list;
    }

    public static String defaultPrimaryKey(BlockOp op) {
        List<InfoCatalog.Option> list = getPrimaryOptions(op);
        return list.isEmpty() ? "" : list.get(0).key;
    }

    public static String defaultSecondaryKey(BlockOp op) {
        List<InfoCatalog.Option> list = getSecondaryOptions(op);
        return list.isEmpty() ? "" : list.get(0).key;
    }
}
