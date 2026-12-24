package dev.mcoo.time;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Short composition notes for the simulated lenses. Kept out of replay/project data. */
public final class ReplayLensNotes {
    private ReplayLensNotes(){}
    public enum Group {
        FILM("135 胶片"), MEDIUM("120 胶片"), ZOOM("摄影变焦"), PRIME("摄影定焦"),
        CINE("电影镜头"), S35("Super 35"), SCOPE("变形宽银幕"), SPECIAL("特殊镜头");
        public final String title;
        Group(String title){this.title=title;}

        private static Group of(LensSpec lens){
            if(lens.film135())return FILM;
            if(lens.mediumFormat())return MEDIUM;
            if(lens.super35())return S35;
            if(lens.squeeze>1)return SCOPE;
            return switch(lens){
                case FISH,MACRO,SHIFT,TILT50,PANCAKE,PIPE,PURPLE -> SPECIAL;
                default -> lens.transmission!=1?CINE:lens.min==lens.max?PRIME:ZOOM;
            };
        }
    }

    public record Entry(String id,Group group,String name,String specs,String hint,String keywords){
        private static Entry of(LensSpec lens){
            var group=Group.of(lens);
            String specs=McooCameraState.specs(lens),hint=shortNote(lens);
            String keywords=String.join(" ",lens.name,specs,group.title,hint,lens.description).toLowerCase(Locale.ROOT);
            return new Entry(lens.name(),group,lens.name,specs,hint,keywords);
        }
    }
    public static final List<Entry> CATALOG=Arrays.stream(LensSpec.values()).map(Entry::of)
            .sorted(Comparator.comparing(Entry::group)).toList();

    public static List<Entry> search(String query){
        if(query.isBlank())return CATALOG;
        var terms=query.strip().toLowerCase(Locale.ROOT).split("\\s+");
        return CATALOG.stream().filter(entry->{
            for(String term:terms)if(!entry.keywords().contains(term))return false;
            return true;
        }).toList();
    }

    private static String shortNote(LensSpec lens){
        return switch(lens){
            case FREE -> "自由变焦 · 大范围试构图";
            case WIDE -> "超广角 · 建筑与大场景";
            case STANDARD -> "标准变焦 · 日常拍摄";
            case PRIME -> "轻量人像 · 半身特写";
            case TELE -> "长焦变焦 · 赛车与飞机";
            case SUPER -> "超长焦 · 远距离拍机";
            case AURORA -> "星野广角 · 夜景风光";
            case STREET -> "街拍广角 · 环境人像";
            case NOCTURNE -> "超大光圈 · 夜景浅景深";
            case LUMEN -> "柔和散景 · 自然近景";
            case VELVET -> "柔润人像 · 逆光特写";
            case SONNET -> "远摄人像 · 背景压缩";
            case CINE25 -> "低呼吸广角 · 室内运镜";
            case CINE35 -> "低呼吸定焦 · 双人中景";
            case CINE50 -> "高速电影定焦 · 暗光拉焦";
            case CINEZOOM -> "恒定通光量 · 连续变焦";
            case SCOPE50 -> "蓝色拉丝 · 夜景车灯";
            case SCOPE75 -> "琥珀拉丝 · 宽银幕特写";
            case TRAVEL -> "一镜走天下 · 旅行变焦";
            case FISH -> "对角线鱼眼 · 夸张透视";
            case SWIRL -> "八羽怪 · 旋焦人像";
            case BUBBLE -> "泡泡散景 · 逆光亮边";
            case MIRROR -> "折返长焦 · 甜甜圈散景";
            case MACRO -> "微距 · 花草与机械细节";
            case LUX28 -> "旁轴广角 · 街巷近景";
            case LUX35 -> "旁轴街拍 · 环境人像";
            case LUX50 -> "旁轴标头 · 静物与人像";
            case NOX35 -> "大光圈广角 · 暗光街拍";
            case NOX50 -> "夜景标头 · 极浅景深";
            case NOX75 -> "大光圈中长焦 · 夜景人像";
            case PK20 -> "电影超广角 · 驾驶舱内景";
            case PK25 -> "电影广角 · 空间推进";
            case PK35 -> "电影标准视角 · 人物中景";
            case PK50 -> "电影中近景 · 对话镜头";
            case PK85 -> "电影人像 · 面部特写";
            case PK135 -> "电影长焦 · 远处细节";
            case CY21 -> "康泰时超广角 · 低机位风光";
            case CY28 -> "好莱坞广角 · 近距离叙事";
            case CY35 -> "康泰时广角 · 复古夜街";
            case CY50 -> "六叶忍者星 · 复古标头";
            case CY85 -> "八叶忍者星 · 复古人像";
            case CY100 -> "康泰时中长焦 · 局部特写";
            case SATURN35 -> "中性拉丝 · 宽银幕夜景";
            case VENUS35 -> "变形广角 · 城市全景";
            case VENUS50 -> "宽银幕中景 · 双人构图";
            case VENUS75 -> "变形人像 · 椭圆散景";
            case VENUS100 -> "变形长焦 · 隔景特写";
            case VENUS135 -> "高倍率变形 · 远摄特写";
            case SHIFT -> "移轴镜头 · 建筑构图";
            case TILT50 -> "铭匠 50mm F1.4 · 倾斜焦平面 · 可旋转";
            case BLOOM -> "七工匠繁花 50mm F1.4 · 炸焦旋焦 · 花瓣状焦外";
            case PANCAKE -> "幻想饼干头 · 超大倍率变焦";
            case PIPE -> "水管头 · 低解析超长焦";
            case PURPLE -> "紫霞仙子 · 趣味紫边";
            case OM28 -> "轻巧老广角 · 旅行街拍";
            case FD35 -> "凹前组风格 · 暖调街景";
            case TAK50 -> "大姑妈 · 暖调柔光";
            case JUP9 -> "木星九号 · 柔焦人像";
            case NIK105 -> "经典人像 · 层次过渡";
            case HEKTOR -> "旁轴远摄 · 低反差风光";
            case MF45 -> "645 广角 · 建筑与环境";
            case MF65 -> "6×7 广角 · 环境人像";
            case MF80 -> "6×6 标头 · 方形构图";
            case MF110 -> "中画幅人像 · 柔和焦外";
            case MF150 -> "中画幅长焦 · 远景压缩";
            case MF90 -> "6×17 宽幅 · 全景风光";
            case BRASS85 -> "匹兹伐 · 强旋焦人像";
            case MF120 -> "中画幅旋焦 · 柔和过渡";
            case MFOPAL -> "中画幅泡泡散景 · 亮边光斑";
        };
    }

    public static String forLens(McooCameraState camera){
        return switch(camera.lens()){
            case FREE -> "先固定机位，用大范围变焦试构图。找到喜欢的视野后，可以换到相近焦距的定焦镜头比较焦外。";
            case WIDE -> "贴近前景，让地面标线或建筑边缘伸向远处。人物尽量放在中间，边角的透视拉伸很明显。";
            case STANDARD -> "24 mm 可以交代整个站台，推到 70 mm 就能突出车门旁的人。用同一支镜头做两个关键帧，可以连续变焦。";
            case PRIME -> "适合半身人像。让人物离背景远一些，用大光圈把身后的灯光化成柔和光斑。";
            case TELE -> "在跑道侧面留出距离，先用 70 mm 收进整架飞机，再推到 200 mm 拍起落架和轮胎触地。";
            case SUPER -> "从远处对准跑道尽头，让飞机和远山在画面里叠在一起。长焦端对微小的机位抖动很敏感。";
            case AURORA -> "大光圈广角适合夜间的开阔地。把地平线压低，让近处的屋檐或树梢勾出天空的轮廓。";
            case STREET -> "近距离拍人物时还能保留街道环境。把焦点放在人物身上，让远处招牌带一点虚化。";
            case NOCTURNE -> "F0.95 全开时清晰范围很窄。试着在近处的车窗和远处路灯之间拉焦，观察光斑怎样散开。";
            case LUMEN -> "焦点前后的过渡柔和。让一层树叶靠近镜头，在枝叶间拍摄中景人物。";
            case VELVET -> "大光圈人像镜头。给人物留出一圈逆光，背景选明暗交错的树丛，轮廓会更突出。";
            case SONNET -> "适合从远处取人物特写。把前景放到画面边缘，让人物和背景分出清晰的层次。";
            case CINE25 -> "低呼吸广角，适合在室内从前景拉焦到门外。拉焦时留意门框，构图变化较小。";
            case CINE35 -> "适合两人同框的中景。在前后错开的两个人之间切换焦点，保持环境在画面里。";
            case CINE50 -> "高速电影定焦适合暗处的细节。给仪表盘和窗外分别设对焦关键帧，做一次缓慢拉焦。";
            case CINEZOOM -> "恒定通光量适合一镜到底的变焦。固定快门、光圈和 ISO，可以更容易看清现场光线的变化。";
            case SCOPE50 -> "横向视野较宽，点光源带蓝色横向拉丝。用一盏车灯从画面侧边掠过，给光迹留出空间。";
            case SCOPE75 -> "2× 变形适合宽银幕特写。将暖色灯点放在人物身后，观察纵向椭圆光斑和琥珀色拉丝。";
            case TRAVEL -> "从广角到远摄都能覆盖。长焦端最大光圈会逐步收至 F8，变焦前要给曝光留出余量。";
            case FISH -> "对角线鱼眼会把边缘直线弯成弧线。让地平线穿过中心，再缓慢俯仰，就能看出弯曲的变化。";
            case SWIRL -> "八羽怪的旋焦在画面外围最明显。让主体居中，背景铺满透光树叶或小灯点，开到 F2 试拍。";
            case BUBBLE -> "焦外亮点带清晰的亮边。逆光下拍花草，把远处细碎的水面反光化成一圈圈气泡。";
            case MIRROR -> "折返结构使失焦点光源呈圆环。光圈固定在 F8，可用对焦距离控制圆环大小，用快门或 ISO 调曝光。";
            case MACRO -> "最近可对焦到 20 厘米。贴近花瓣或机械零件，稍微收小光圈，让更多表面细节进入清晰范围。";
            case LUX28 -> "适合狭窄街巷的环境特写。让前景靠近画面一侧，另一侧留给延伸出去的街道。";
            case LUX35 -> "适合带环境的夜间人像。把人物放在橱窗边，让身后的光点交代街道的纵深。";
            case LUX50 -> "标准视角适合自然的近景。让焦点沿桌面上的几件物品移动，观察明暗交界处的过渡。";
            case NOX35 -> "F1.2 能在较宽的视野里分离前后景。让主体靠近镜头，同时保留身后的建筑轮廓。";
            case NOX50 -> "全开时景深极浅。最近对焦距离为 1 米，拍近景时先确认机位与主体的距离。";
            case NOX75 -> "适合低照度下的紧凑人像。让远处的大面积暖光衬在人物肩后，保留暗部轮廓。";
            case PK20 -> "Super 35 系列中视野最宽的一支。适合狭小驾驶舱或室内建立镜头，靠近前景能加强移动感。";
            case PK25 -> "适合沿走廊或机库中轴线推进。让两侧立柱从画面边缘依次掠过，表现空间深度。";
            case PK35 -> "适合人物与环境并重的中景。切换同系列焦段时可沿用相近的通光量设置。";
            case PK50 -> "在 Super 35 画幅上适合中近景。让主体从一侧入画，在动作落点处预设焦距和焦点。";
            case PK85 -> "适合从人群中取出单个人物。用前景遮挡做转场，主体出现时再把焦点拉回来。";
            case PK135 -> "适合远距离细节和局部特写。给移动主体留足前方空间，降低摇镜速度。";
            case CY21 -> "贴近地面取景，利用宽阔的前景强调铁轨、路面或机翼的延伸感。";
            case CY28 -> "近摄能力适合把小道具放在前景，再把焦点移到后方人物，保留完整的空间关系。";
            case CY35 -> "适合夜街中景。搭配胶片模拟，让亮光从画面边缘进入，观察高光附近的反差变化。";
            case CY50 -> "六叶片的忍者星散景很有辨识度。对准近景，把串灯放到远处，逐档收小光圈比较光斑边缘。";
            case CY85 -> "八叶片忍者星适合人像和夜灯。把焦点放在人物轮廓上，让背景灯点在两侧散开。";
            case CY100 -> "中长焦适合拍手部、乐器或车身标志。背景留一小块亮色，就能衬出主体。";
            case SATURN35 -> "变形宽视角搭配中性拉丝，适合混合色温夜景。把灯光沿横向错开，避免光迹叠在主体上。";
            case VENUS35 -> "宽阔的横向视野适合拍城市天际线。让近处人物横穿画面，远处保留建筑群。";
            case VENUS50 -> "适合宽银幕双人构图。让两个人分别站在画面两侧，用中间的留白表现距离。";
            case VENUS75 -> "适合侧面人像和车内近景。把窗外路灯放到焦外，观察椭圆光斑的纵横比例。";
            case VENUS100 -> "适合隔着前景拍摄远处主体。保留两侧少量虚化遮挡，让视线集中在画面中央。";
            case VENUS135 -> "1.8× 变形长焦适合远距离特写。把点光源放在主体后方，突出纵向拉长的焦外光斑。";
            case SHIFT -> "适合建筑构图。先让机位保持水平，用垂直线检查透视；回放中的机位和俯仰由 Flashback 控制。";
            case TILT50 -> "只改变焦平面的倾斜和旋转方向，不移动镜头光轴。适合桌面、铁轨或建筑边缘的选择性清晰效果。";
            case BLOOM -> "七工匠繁花将旋焦、场曲、球差和高光溢出叠加成明显的炸焦效果。它不是清晰度提升，建议收至 F2.8 以上检查主体边缘。";
            case PANCAKE -> "幻想镜头覆盖极大的变焦范围。试着从城市全景连续推到远处的车牌，长焦段要放慢变焦速度。";
            case PIPE -> "固定 F36 的超长焦，成像刻意保留低解析感。适合远距离观察镜头，近于 10 米的目标无法合焦。";
            case PURPLE -> "适合逆光下的趣味特写。把高反差的枝叶放在亮天空前，观察边缘的紫色变化。";
            case OM28 -> "轻巧的老广角适合旅行画面。靠近门框或路牌，让近处细节和远处风景同时入画。";
            case FD35 -> "搭配彩色负片拍午后街景，老镜头偏暖的高光适合表现斜照在墙面的阳光。";
            case TAK50 -> "搭配胶片模拟，强光附近会出现温暖的柔光。让夕阳刚好越过屋檐，观察亮部向暗部的过渡。";
            case JUP9 -> "适合柔和的人像近景。搭配胶片模拟和侧逆光，让发丝附近的高光轻轻扩散。";
            case NIK105 -> "用中长焦把人物从街道背景里分离出来。让人物身后依次出现近墙、树木和远景，观察层次过渡。";
            case HEKTOR -> "适合低反差的远景。搭配黑白胶片，让前后几层山脊在薄雾里逐渐淡去。";
            case MF45 -> "源自 645 广角。回放沿用当前画幅，拍建筑时可先后退几步，在画面边缘留出环境。";
            case MF65 -> "源自 6×7 系统。适合静态环境人像，让人物周围留有可辨认的空间线索。";
            case MF80 -> "源自 6×6 标准镜头。尝试方形输出，把主体放在中轴，用两侧光线平衡画面。";
            case MF110 -> "适合大光圈人像。对焦到人物面部，把背景移远，让人物从柔和的色块中浮现。";
            case MF150 -> "适合远景中的局部构图。选择较远的机位，把不同距离的建筑叠成几层。";
            case MF90 -> "源自 6×17 宽幅系统。可以在 Flashback 中另选宽画幅，用横向延伸的桥梁或列车串起画面。";
            case BRASS85 -> "旋焦和边缘场曲都很强。把主体留在中心，让树叶间的亮点围住它，收小光圈可减弱旋转感。";
            case MF120 -> "长焦旋焦带柔和的过渡。让主体与树林拉开距离，在外围留下有方向感的散景。";
            case MFOPAL -> "焦外亮点有明亮的环边。用远处水面反光或零散灯串作背景，避免光圈相互挤成一片。";
        };
    }
}
