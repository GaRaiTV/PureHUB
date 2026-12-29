package local.purehub.app

import kotlinx.serialization.Serializable

// Values are percentages, in the order shown in the editor.
@Serializable
data class GlassProfile(val glass:Int, val shine:Int, val frost:Int, val panel:Int) {
    fun valid()=listOf(glass,shine,frost,panel).all { it in 0..100 }
}

internal val Neutral.preset get()=when(this) {
    Neutral.White -> GlassProfile(70,75,35,65)
    Neutral.Milk -> GlassProfile(45,55,50,50)
    Neutral.Silver -> GlassProfile(60,85,45,60)
    Neutral.Graphite -> GlassProfile(55,40,60,55)
    Neutral.Black -> GlassProfile(35,25,70,40)
}
internal val RingTone.preset get()=when(this) {
    RingTone.Lime -> GlassProfile(54,70,40,58)
    RingTone.Mint -> GlassProfile(64,65,48,61)
    RingTone.Sky -> GlassProfile(50,72,55,54)
    RingTone.Violet -> GlassProfile(43,64,62,48)
    RingTone.Pink -> GlassProfile(58,68,44,56)
    RingTone.Orange -> GlassProfile(48,60,42,50)
    RingTone.Coral -> GlassProfile(40,56,52,46)
}
internal val profileKeys=(RingTone.entries.map { it.name }+Neutral.entries.map { it.name }).toSet()
internal val Appearance.shadeKey get()=neutral?.name ?: tint.name
internal val Appearance.preset get()=neutral?.preset ?: tint.preset
internal val Appearance.currentGlass get()=GlassProfile(glassTransparency,shine,frost,transparency)
private fun Appearance.load(p:GlassProfile) = copy(
    glassTransparency=p.glass,shine=p.shine,frost=p.frost,transparency=p.panel)

// The current values are also used by old installations. Only stash an override
// when leaving the shade. Returning to a preset removes the stored override.
private fun Appearance.stash() = if(currentGlass==preset) profiles-shadeKey
    else profiles+(shadeKey to currentGlass)

internal fun Appearance.selectShade(color:RingTone=tint, neutralColor:Neutral?=null):Appearance {
    val saved=if(glass) stash() else profiles
    val next=copy(glass=true,tint=color,neutral=neutralColor,
        classicPanel=if(glass) classicPanel else transparency)
    return next.copy(profiles=saved-next.shadeKey).load(saved[next.shadeKey] ?: next.preset)
}

internal fun Appearance.switchStyle(toGlass:Boolean):Appearance = when {
    toGlass==glass -> this
    toGlass -> selectShade(tint,neutral)
    else -> copy(glass=false,profiles=stash(),transparency=classicPanel,reducedEffects=false)
}

internal fun Appearance.restoreShade()=copy(profiles=profiles-shadeKey).load(preset)
internal fun Appearance.resetDesign()=Appearance(showSavings=showSavings,showGoal=showGoal,motivation=motivation)
