package jp.ikanoshiokara.pixelpilot.domain.input

import jp.ikanoshiokara.pixelpilot.model.input.InputEvent
import jp.ikanoshiokara.pixelpilot.model.input.KeyboardUsage

/**
 * アプリ内のキー配列で使う、トグル式の修飾キー(docs/design/v2.0-standard.md 5.2)。左側の修飾キーの Usage を送る。
 * ラベル(Ctrl / ⌘ など)はホストの OS に合わせて表示側で決める。
 */
enum class ModifierKey(val usage: Int) {
    CONTROL(KeyboardUsage.LEFT_CONTROL),
    SHIFT(KeyboardUsage.LEFT_SHIFT),
    ALT(KeyboardUsage.LEFT_ALT),

    /** Windows キー / ⌘。 */
    GUI(KeyboardUsage.LEFT_GUI),
}

/** トグル式の修飾キーの状態。 */
enum class ModifierState {
    /** オフ。 */
    OFF,

    /** 次のキー 1 回にだけ効く(タップでオン)。そのキーを押すとオフに戻る。 */
    LATCHED,

    /** 固定(長押しでオン)。もう一度タップするか長押しするまで、ホストに押したままにする。 */
    LOCKED,
}

/**
 * アプリ内のキー配列の操作を、キーの押下・解放([InputEvent.Key])の列にする(docs/design/v2.0-standard.md 5.2)。
 * UI から切り離したロジックで、画面はタッチをここに渡し、返ってきたイベントを InputTransport で送る。
 *
 * - 文字キー・特殊キーは、指が触れたら押下、離したら解放を送る(押しっぱなしでホストのキーリピートが効く)。[press] / [release]
 * - 記号・数字は配列の (Usage, 修飾キー) を 1 回で打つ。Shift の状態によらず、その文字のとおりに打つ。[type]
 * - 修飾キーはトグル式。タップで [ModifierState.LATCHED](次のキーまで保持)、長押しで [ModifierState.LOCKED](固定)。
 *   - LATCHED の修飾キーは、次のキーの押下の直前に押し、そのキーの解放の直後に離す。
 *   - LOCKED の修飾キーは、固定した時点でホストに押し、固定を解いた時点で離す(Alt を固定して Tab を繰り返す、など)。
 *     固定して、ほかのキーを押さずに解くと、修飾キーだけを押して離したことになる(Windows キーでスタートメニューを開く、など)。
 *
 * 1 つの修飾キーを複数のキーのために押している場合(複数の指で押している場合)は、どれにも要らなくなった時点で離す。
 */
class KeyboardInterpreter {
    private val states: MutableMap<ModifierKey, ModifierState> =
        ModifierKey.entries.associateWithTo(LinkedHashMap()) { ModifierState.OFF }

    // 型は Kotlin のコレクションにする(JDK 21 の LinkedHashSet.reversed() に解決されると、古い実行環境で NoSuchMethodError になる)
    /** ホストに押下を送っている修飾キーの Usage(押した順)。 */
    private val heldModifiers: MutableSet<Int> = LinkedHashSet()

    /** 押下中のキーの Usage と、そのキーのために押した修飾キー(LATCHED だったもの)の Usage。 */
    private val heldKeys: MutableMap<Int, Set<Int>> = LinkedHashMap()

    /** 修飾キーごとの状態。 */
    val modifiers: Map<ModifierKey, ModifierState> get() = states.toMap()

    /** [key] の状態。 */
    fun stateOf(key: ModifierKey): ModifierState = states.getValue(key)

    /** 修飾キーをタップした。OFF → LATCHED、LATCHED → OFF、LOCKED → OFF(離す)。 */
    fun tapModifier(key: ModifierKey): List<InputEvent.Key> = when (stateOf(key)) {
        ModifierState.OFF -> {
            states[key] = ModifierState.LATCHED
            emptyList()
        }
        ModifierState.LATCHED -> {
            states[key] = ModifierState.OFF
            emptyList()
        }
        ModifierState.LOCKED -> {
            states[key] = ModifierState.OFF
            releaseModifiersIfUnused(listOf(key.usage))
        }
    }

    /** 修飾キーを長押しした。LOCKED でなければ LOCKED にして押す。LOCKED なら固定を解く。 */
    fun longPressModifier(key: ModifierKey): List<InputEvent.Key> {
        if (stateOf(key) == ModifierState.LOCKED) return tapModifier(key)
        states[key] = ModifierState.LOCKED
        return pressModifiers(listOf(key.usage))
    }

    /**
     * キーに指が触れた。LATCHED の修飾キーを押してから、キーを押す。LATCHED の修飾キーはこれで OFF に戻る。
     * 既に押下中のキーは何もしない。
     *
     * @param usage 修飾キーではないキーの Usage。
     */
    fun press(usage: Int): List<InputEvent.Key> {
        require(!KeyboardUsage.isModifier(usage)) { "修飾キーは tapModifier / longPressModifier で扱う: 0x${usage.toString(16)}" }
        if (usage in heldKeys) return emptyList()
        val latched = consumeLatched()
        val events = pressModifiers(latched)
        heldKeys[usage] = latched
        return events + InputEvent.Key(usage, pressed = true)
    }

    /** キーから指が離れた。キーを離してから、そのキーのために押した修飾キーを離す。押下中でないキーは何もしない。 */
    fun release(usage: Int): List<InputEvent.Key> {
        val modifiers = heldKeys.remove(usage) ?: return emptyList()
        return listOf(InputEvent.Key(usage, pressed = false)) + releaseModifiersIfUnused(modifiers.reversed())
    }

    /**
     * 文字(記号・数字)を 1 回打つ。キーは文字を表すため、Shift の状態によらず [stroke] のとおりに打つ
     * (Shift がオンでも `1` は `1` のまま。docs/design/v2.0-standard.md 5.2)。
     *
     * - [stroke] の修飾キーと、LATCHED の修飾キー(Shift を除く)を押したまま、キーを押して離す。
     *   LATCHED の修飾キーは Shift も含めてこれで OFF に戻る(「次のキー」はこの文字)。
     * - ホストに押したままの修飾キー(LOCKED など)は押し直さず、離しもしない。
     *   ただし Shift を押したままで、[stroke] が Shift を使わない場合は、打つ間だけ Shift を離して押し直す。
     */
    fun type(stroke: KeyStroke): List<InputEvent.Key> {
        val shift = ModifierKey.SHIFT.usage
        val modifiers = LinkedHashSet(stroke.modifiers + (consumeLatched() - shift))
        modifiers.removeAll(heldModifiers)
        val events = KeyStroke(stroke.usage, modifiers).toInputEvents()
        return if (shift in heldModifiers && shift !in stroke.modifiers) {
            listOf(InputEvent.Key(shift, pressed = false)) + events + InputEvent.Key(shift, pressed = true)
        } else {
            events
        }
    }

    /**
     * 押しているキーと修飾キーをすべて離し、修飾キーを OFF に戻す。画面を閉じるときなどに使う。
     * キー → 修飾キーの順に離す。
     */
    fun cancel(): List<InputEvent.Key> {
        val events = heldKeys.keys.toList().asReversed().map { InputEvent.Key(it, pressed = false) } +
            heldModifiers.toList().asReversed().map { InputEvent.Key(it, pressed = false) }
        heldKeys.clear()
        heldModifiers.clear()
        states.keys.forEach { states[it] = ModifierState.OFF }
        return events
    }

    /** LATCHED の修飾キーを OFF に戻し、その Usage を返す。 */
    private fun consumeLatched(): Set<Int> {
        val latched = states.filterValues { it == ModifierState.LATCHED }.keys
        latched.forEach { states[it] = ModifierState.OFF }
        return latched.mapTo(LinkedHashSet()) { it.usage }
    }

    /** まだ押していない修飾キーを押す。 */
    private fun pressModifiers(usages: Collection<Int>): List<InputEvent.Key> =
        usages.filter { heldModifiers.add(it) }.map { InputEvent.Key(it, pressed = true) }

    /** 押している修飾キーのうち、LOCKED でもなく、押下中のどのキーにも要らないものを離す。 */
    private fun releaseModifiersIfUnused(usages: Collection<Int>): List<InputEvent.Key> =
        usages.filter { usage ->
            usage in heldModifiers &&
                states.none { (key, state) -> key.usage == usage && state == ModifierState.LOCKED } &&
                heldKeys.values.none { usage in it }
        }.map {
            heldModifiers.remove(it)
            InputEvent.Key(it, pressed = false)
        }
}
