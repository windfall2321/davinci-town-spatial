package com.davincitown.spatial.domain

data class ExplorationGuide(val instruction: String, val target: String? = null)

fun explorationGuide(chapter: Int, node: String, cards: List<ClueCard>): ExplorationGuide {
    fun missing(id: String) = cards.none { it.id == id }
    val finish = "线索已集齐。读完下方对白，进入下一章。"
    if (chapter == 0) return when {
        node == "D" && missing("page") -> ExplorationGuide("看回廊中央的桌子，点「缺角手稿」。", "page")
        node != "B" && (missing("rope") || missing("case")) ->
            ExplorationGuide("点「钟楼下」路牌下的蓝色圆点移动。", "B")
        missing("rope") -> ExplorationGuide("抬头看钟楼，点悬在高处的「钟绳」。", "rope")
        missing("case") -> ExplorationGuide("平视钟楼底部，点「玻璃后的装置」。", "case")
        missing("page") -> ExplorationGuide("点「面向目标」，再点回廊的蓝色圆点。", "D")
        else -> ExplorationGuide(finish)
    }
    val instruction = when (chapter) {
        1 -> when {
            missing("pump") -> "到抽水机旁，点曲柄，观察喷泉的变化。"
            missing("reflect") -> "到河岸刺柏旁，低头看水里的树。"
            missing("cloth") -> "沿河找旋转桥，点桥上的布条。"
            else -> finish
        }
        2 -> when {
            missing("cart") -> "点小车推动它，共推四次，观察落下的石子。"
            missing("diver") -> "到湖边查看潜水装置，沿着皮管找出口。"
            missing("bag") -> "到水仙丛，低头找花间的布袋。"
            else -> finish
        }
        3 -> when {
            missing("note") -> "先拿起铜镜，再点书桌上的笔记读镜像字。"
            missing("cart") -> "点自走车，等它停在标记点。"
            missing("easel") -> "到画架前，点盖着布的画，等底稿显现。"
            else -> finish
        }
        4 -> when {
            missing("lyre") -> "点马头银琴，等琴声结束，观察骑士的手臂。"
            missing("letter") -> "到兵器区的书桌前，读桌上的信。"
            missing("city") -> "回到理想城前，点模型观察窗户的朝向。"
            else -> finish
        }
        5 -> when {
            missing("screw") -> "到空气螺旋旁，抬头点螺旋。"
            missing("wing") && node != "C" -> "先点「扑翼机正前」蓝点，找准观察角度。"
            missing("wing") -> "抬头点扑翼机，观察翼骨拼成的剪影。"
            missing("chute") -> "到降落伞下，点绳结上的小布条。"
            else -> finish
        }
        else -> "对照右侧圆盘卡，每点一次转 45°。先调上排，再调下排。"
    }
    return ExplorationGuide(instruction)
}
