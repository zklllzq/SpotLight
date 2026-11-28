package com.xmankevin.lightspot.cli

/**
 * 观察结果里每个命中点露出来多少：full 整块看得见、partial 被顶栏/底栏/侧栏压住一截、covered 完全压住。
 * 和点按用同一套可点几何（[CliHitTargets.tappable]）；资讯卡另要求整张落在列表空档里。
 */
object CliHitVisibilityPolicy {
    const val StateKey = "visible"
    const val Full = "full"
    const val Partial = "partial"
    const val Covered = "covered"
    /** 可点区域占整块的这一比例以上算整块看得见，容掉几像素取整。 */
    const val FullAreaRatio = 0.98f

    fun of(id: String, frame: CliWindowFrame?): String? {
        val raw = CliHitTargets.get(id) ?: return null
        val shown = CliHitTargets.tappable(id, frame) ?: return Covered
        if (id.startsWith("article.card.")) {
            val lane = CliHitTargets.viewport(CliPaneModel.SurfaceNews)?.let {
                CliListFlingLane.open(it, CliPaneModel.SurfaceNews)
            }
            if (lane != null && raw.centerX() in lane.left..lane.right) {
                return if (CliRowLanePolicy.fits(raw, lane)) Full else Partial
            }
        }
        return classify(raw, shown)
    }

    fun classify(raw: CliHitTargets.Box, shown: CliHitTargets.Box): String =
        if (shown.area() >= raw.area() * FullAreaRatio) Full else Partial
}
