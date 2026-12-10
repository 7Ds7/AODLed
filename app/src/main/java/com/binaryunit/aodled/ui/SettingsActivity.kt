package com.binaryunit.aodled.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.graphics.Path
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.util.Linkify
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.children
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import com.binaryunit.aodled.R
import com.binaryunit.aodled.colour.Palette
import com.binaryunit.aodled.colour.hexOf
import com.binaryunit.aodled.colour.hueSaturationBrightness
import com.binaryunit.aodled.colour.parseHex
import com.binaryunit.aodled.colour.pickedColour
import com.binaryunit.aodled.colour.visibleOnBlack
import com.binaryunit.aodled.config.Animation
import com.binaryunit.aodled.config.ColourMode
import com.binaryunit.aodled.config.FilterMode
import com.binaryunit.aodled.config.LightConfig
import com.binaryunit.aodled.config.LightOff
import com.binaryunit.aodled.config.Prefs
import com.binaryunit.aodled.config.SeenApps
import com.binaryunit.aodled.config.Style
import com.binaryunit.aodled.config.withFilterList
import com.binaryunit.aodled.config.withoutPackages
import com.binaryunit.aodled.platform.AodBrightness
import com.binaryunit.aodled.platform.OneUi
import com.binaryunit.aodled.render.cutoutPath
import com.binaryunit.aodled.render.effectiveAnimation
import com.binaryunit.aodled.service.LightListenerService
import com.binaryunit.aodled.service.OverlaySwitch
import com.binaryunit.aodled.shizuku.ShizukuGrant
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.google.android.material.snackbar.Snackbar

internal const val DISABLED_ALPHA = 0.38f // Material's opacity for disabled content

class SettingsActivity : AppCompatActivity() {
    private lateinit var prefs: Prefs
    private lateinit var cfg: LightConfig
    private lateinit var statusRows: LinearLayout
    private lateinit var enabledSwitch: MaterialSwitch
    private lateinit var otherProfilesSwitch: MaterialSwitch
    private lateinit var batteryIconSwitch: MaterialSwitch
    private lateinit var brightAodSwitch: MaterialSwitch
    private lateinit var aodBrightness: AodBrightness
    private lateinit var lightSettings: View
    private lateinit var palette: ChipGroup
    private lateinit var customChip: Chip
    private lateinit var styleMenu: StyleMenu
    private var cutout: Path? = null
    private var binding = false // true while syncing controls from cfg, so listeners don't save

    private val animations = mapOf(Animation.OFF to R.id.anim_off, Animation.PULSE to R.id.anim_pulse, Animation.MOTION to R.id.anim_motion)
    private val colourModes = mapOf(ColourMode.APP to R.id.colour_app, ColourMode.FIXED to R.id.colour_fixed)
    private val lightOffs = mapOf(LightOff.ON_DISMISS to R.id.off_dismiss, LightOff.ON_UNLOCK to R.id.off_unlock)
    private val dndModes = mapOf(true to R.id.dnd_respect, false to R.id.dnd_ignore)
    private val filterModes = mapOf(FilterMode.ALL to R.id.filter_all, FilterMode.ALLOW to R.id.filter_allow, FilterMode.IGNORE to R.id.filter_ignore)

    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) postTest()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        // Edge to edge (targetSdk 35): keep the toolbar below the status bar and the last button above the nav bar
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { root, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            root.updatePadding(top = bars.top)
            findViewById<View>(R.id.content).updatePadding(bottom = bars.bottom)
            insets
        }
        findViewById<MaterialToolbar>(R.id.toolbar).apply {
            inflateMenu(R.menu.settings)
            setOnMenuItemClickListener {
                when (it.itemId) {
                    R.id.about -> showAbout()
                    R.id.close -> finish() // only closes this screen; the light keeps running in its services
                }
                true
            }
        }
        prefs = Prefs(this)
        statusRows = findViewById(R.id.status_rows)
        lightSettings = findViewById(R.id.light_settings)
        palette = findViewById(R.id.palette)
        enabledSwitch = findViewById(R.id.enabled)
        enabledSwitch.setOnCheckedChangeListener { _, on -> if (!binding) save(cfg.copy(enabled = on)) }
        batteryIconSwitch = findViewById(R.id.battery_icon)
        batteryIconSwitch.setOnCheckedChangeListener { _, on -> if (!binding) save(cfg.copy(batteryIcon = on)) }
        aodBrightness = AodBrightness(this)
        brightAodSwitch = findViewById(R.id.bright_aod)
        brightAodSwitch.setOnCheckedChangeListener { _, on ->
            if (binding) return@setOnCheckedChangeListener
            if (!aodBrightness.set(on)) Snackbar.make(findViewById(R.id.root), R.string.bright_aod_failed, Snackbar.LENGTH_LONG).show()
            syncControls()
        }
        findViewById<View>(R.id.help_bright_aod).setOnClickListener { showHelp(it, R.string.help_bright_aod) }
        otherProfilesSwitch = findViewById(R.id.other_profiles)
        otherProfilesSwitch.setOnCheckedChangeListener { _, on ->
            if (binding) return@setOnCheckedChangeListener
            if (on) save(cfg.copy(includeOtherProfiles = true)) else leaveOutOtherProfiles()
        }

        findViewById<View>(R.id.help_status).setOnClickListener { showHelp(it, R.string.help_status) }
        findViewById<View>(R.id.help_other_profiles).setOnClickListener { showHelp(it, R.string.help_other_profiles, above = true) }
        findViewById<View>(R.id.help_filter).setOnClickListener { showHelp(it, R.string.help_filter, above = true) }
        findViewById<View>(R.id.help_light_off).setOnClickListener { showHelp(it, R.string.help_light_off, above = true) }
        findViewById<View>(R.id.help_respect_dnd).setOnClickListener { showHelp(it, R.string.help_respect_dnd, above = true) }
        cutout = cutoutPath()
        buildStyleMenu()
        // Clicks, not checks: tapping Pulse when it's already in use opens its settings again
        findViewById<View>(R.id.anim_off).setOnClickListener { save(cfg.copy(animation = Animation.OFF)) }
        findViewById<View>(R.id.anim_pulse).setOnClickListener { editPulse() }
        findViewById<View>(R.id.anim_motion).setOnClickListener { save(cfg.copy(animation = Animation.MOTION)) }
        bindToggle(R.id.colour_group, colourModes) { cfg.copy(colourMode = it) }
        bindToggle(R.id.light_off_group, lightOffs) { cfg.copy(lightOff = it) }
        bindToggle(R.id.dnd_group, dndModes) { cfg.copy(respectDnd = it) }
        // Clicks, not checks: tapping the list already in use opens it again
        findViewById<View>(R.id.filter_all).setOnClickListener { save(cfg.copy(filterMode = FilterMode.ALL)) }
        findViewById<View>(R.id.filter_allow).setOnClickListener { editFilterList(FilterMode.ALLOW) }
        findViewById<View>(R.id.filter_ignore).setOnClickListener { editFilterList(FilterMode.IGNORE) }
        // Spoken as "Animation: Off", so an option makes sense when reached by touch rather than after its label
        mapOf(
            R.id.animation_group to R.string.setting_animation, R.id.colour_group to R.string.setting_colour,
            R.id.filter_group to R.string.setting_filter, R.id.light_off_group to R.string.setting_light_off,
            R.id.dnd_group to R.string.setting_respect_dnd,
        ).forEach { (group, label) ->
            findViewById<ViewGroup>(group).children.forEach {
                it.contentDescription = getString(R.string.option_description, getString(label), (it as Button).text)
            }
        }
        buildPalette()

        findViewById<View>(R.id.adjust).setOnClickListener { startActivity(Intent(this, EditorActivity::class.java)) }
        findViewById<View>(R.id.test).setOnClickListener {
            // Android 12 has no notification permission: notifications are allowed by default
            if (Build.VERSION.SDK_INT < 33 ||
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            ) {
                postTest()
            } else {
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        cfg = prefs.load() // the editor may have changed the style
        syncControls()
        buildStatusRows()
    }

    private fun <T> bindToggle(groupId: Int, ids: Map<T, Int>, update: (T) -> LightConfig) {
        findViewById<MaterialButtonToggleGroup>(groupId).addOnButtonCheckedListener { _, id, checked ->
            if (!checked || binding) return@addOnButtonCheckedListener
            save(update(ids.entries.first { it.value == id }.key))
        }
    }

    /** Opens [mode]'s list; Done saves it and switches to it, and a list saved empty is deleted, with an Undo. */
    private fun editFilterList(mode: FilterMode) {
        syncControls() // the tap checked this option; it waits for Done
        val before = cfg
        showAppFilter(mode, if (mode == FilterMode.ALLOW) cfg.allowList else cfg.ignoreList, cfg.includeOtherProfiles) { picked ->
            save(cfg.withFilterList(mode, picked) ?: return@showAppFilter)
            if (picked.isEmpty()) Snackbar.make(
                findViewById(R.id.root),
                if (mode == FilterMode.ALLOW) R.string.filter_allow_deleted else R.string.filter_ignore_deleted,
                Snackbar.LENGTH_LONG,
            ).setAction(R.string.undo) {
                // The list comes back, and the filter as it was before
                save(
                    if (mode == FilterMode.ALLOW) cfg.copy(filterMode = before.filterMode, allowList = before.allowList)
                    else cfg.copy(filterMode = before.filterMode, ignoreList = before.ignoreList)
                )
            }.show()
        }
    }

    /** Off forgets other profiles' apps and takes them off both lists; asks first when that changes a list. */
    private fun leaveOutOtherProfiles() {
        val listed = otherProfilePackages(cfg.allowList + cfg.ignoreList)
        fun apply() {
            save(cfg.copy(includeOtherProfiles = false).withoutPackages(listed))
            SeenApps(this).forget(own = false)
        }
        if (listed.isEmpty()) return apply()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.other_profiles_off_title)
            .setMessage(resources.getQuantityString(R.plurals.other_profiles_off_message, listed.size, listed.size))
            .setPositiveButton(R.string.other_profiles_off) { _, _ -> apply() }
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener { syncControls() } // Cancel turns the switch back on
            .show()
    }

    /** Opens the pulse settings; Done saves them and switches to Pulse. */
    private fun editPulse() {
        syncControls() // the tap checked Pulse; it waits for Done
        showPulse(cfg.pulse) { save(cfg.copy(animation = Animation.PULSE, pulse = it)) }
    }

    private fun postTest() {
        TestNotifier.post(this)
        Snackbar.make(findViewById(R.id.root), R.string.test_sent, Snackbar.LENGTH_LONG).show()
    }

    private fun showAbout() {
        val version = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0)).versionName
        } else {
            @Suppress("DEPRECATION") packageManager.getPackageInfo(packageName, 0).versionName
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.app_name)
            .setMessage(getString(R.string.about_version, version) + "\n\n" + getString(R.string.about_links))
            .setPositiveButton(android.R.string.ok, null)
            .show()
        // Tapping a link opens the browser; the app itself has no internet permission
        dialog.findViewById<TextView>(android.R.id.message)?.let { Linkify.addLinks(it, Linkify.WEB_URLS) }
    }

    private fun buildStyleMenu() {
        styleMenu = StyleMenu(findViewById(R.id.style_field), findViewById(R.id.style_menu), cutout) {
            if (!binding) save(cfg.copy(style = it))
        }
    }

    private fun buildPalette() {
        val names = resources.getStringArray(R.array.palette_names)
        Palette.ALL.forEachIndexed { i, colour ->
            palette.addView(Chip(this, null, com.google.android.material.R.attr.chipStyle).apply {
                id = View.generateViewId()
                tag = colour
                text = names[i]
                isCheckable = true
                chipIcon = getDrawable(R.drawable.ic_ring)
                chipIconTint = ColorStateList.valueOf(colour)
                isChipIconVisible = true
            })
        }
        // Custom opens the picker on every tap; it's checked by syncControls once a custom colour is saved
        customChip = Chip(this, null, com.google.android.material.R.attr.chipStyle).apply {
            id = View.generateViewId()
            text = getString(R.string.colour_custom)
            isCheckable = true
            chipIcon = getDrawable(R.drawable.ic_ring)
            isChipIconVisible = true
            setOnClickListener { showColourPicker() }
        }
        palette.addView(customChip)
        palette.setOnCheckedStateChangeListener { group, checkedIds ->
            if (binding || checkedIds.isEmpty()) return@setOnCheckedStateChangeListener
            val colour = group.findViewById<Chip>(checkedIds[0]).tag as? Int ?: return@setOnCheckedStateChangeListener
            save(cfg.copy(fixedColour = colour))
        }
    }

    private fun showColourPicker() {
        val view = layoutInflater.inflate(R.layout.dialog_colour, null)
        val preview = view.findViewById<ImageView>(R.id.preview)
        val warning = view.findViewById<View>(R.id.contrast_warning)
        val hue = view.findViewById<Slider>(R.id.hue)
        val saturation = view.findViewById<Slider>(R.id.saturation)
        val brightness = view.findViewById<Slider>(R.id.brightness)
        val hex = view.findViewById<EditText>(R.id.hex)
        // The colour that OK saves: from the sliders, or exactly as typed in the hex field
        var colour = cfg.fixedColour
        // Sliders and hex field follow each other; syncing stops each from echoing back into the other
        var syncing = false
        fun show() {
            preview.imageTintList = ColorStateList.valueOf(colour)
            warning.visibility = if (visibleOnBlack(colour)) View.INVISIBLE else View.VISIBLE
        }
        fun setSliders() {
            val (h, s, v) = hueSaturationBrightness(colour)
            syncing = true
            hue.value = h
            saturation.value = s
            brightness.value = v
            syncing = false
        }
        fun setHex() {
            syncing = true
            hex.setText(hexOf(colour))
            syncing = false
        }
        setSliders()
        setHex()
        show()
        val fromSliders = Slider.OnChangeListener { _, _, _ ->
            if (syncing) return@OnChangeListener
            colour = pickedColour(hue.value, saturation.value, brightness.value)
            setHex()
            show()
        }
        listOf(hue, saturation, brightness).forEach { it.addOnChangeListener(fromSliders) }
        hex.doAfterTextChanged { text ->
            if (syncing) return@doAfterTextChanged
            colour = parseHex(text.toString()) ?: return@doAfterTextChanged
            setSliders()
            show()
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.colour_custom_title)
            .setView(view)
            .setPositiveButton(android.R.string.ok) { _, _ -> save(cfg.copy(fixedColour = colour)) }
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener { syncControls() } // a cancelled pick leaves the previous chip checked
            .show()
    }

    private fun save(c: LightConfig) {
        cfg = c
        prefs.save(c)
        syncControls()
    }

    private fun syncControls() {
        binding = true
        enabledSwitch.isChecked = cfg.enabled
        setTreeEnabled(lightSettings, cfg.enabled)
        styleMenu.show(cfg.style)
        // Ripple and Radar only exist in motion: Motion shows as chosen and Off and Pulse can't be picked.
        // A dot on Motion pulses (effectiveAnimation): Motion can't be picked and shows as Pulse.
        findViewById<MaterialButtonToggleGroup>(R.id.animation_group)
            .check(animations.getValue(effectiveAnimation(cfg.style, cfg.animation)))
        when (cfg.style) {
            Style.RIPPLE, Style.RADAR -> listOf(R.id.anim_off, R.id.anim_pulse)
            Style.DOT -> listOf(R.id.anim_motion)
            else -> emptyList()
        }.forEach { findViewById<View>(it).isEnabled = false }
        findViewById<MaterialButtonToggleGroup>(R.id.colour_group).check(colourModes.getValue(cfg.colourMode))
        findViewById<MaterialButtonToggleGroup>(R.id.light_off_group).check(lightOffs.getValue(cfg.lightOff))
        findViewById<MaterialButtonToggleGroup>(R.id.dnd_group).check(dndModes.getValue(cfg.respectDnd))
        otherProfilesSwitch.isChecked = cfg.includeOtherProfiles
        batteryIconSwitch.isChecked = cfg.batteryIcon
        // Read from the system, so it shows what's really set; only switchable with the permission. After
        // setTreeEnabled above: it stays switchable while AODLed is off, so a brightened AOD can be put back
        brightAodSwitch.isChecked = aodBrightness.isBright()
        brightAodSwitch.isEnabled = Status.switchGranted(this)
        findViewById<MaterialButtonToggleGroup>(R.id.filter_group).check(filterModes.getValue(cfg.filterMode))
        palette.visibility = if (cfg.colourMode == ColourMode.FIXED) View.VISIBLE else View.GONE
        val preset = (0 until palette.childCount).map { palette.getChildAt(it) as Chip }
            .firstOrNull { it.tag == cfg.fixedColour }
        palette.check((preset ?: customChip).id)
        customChip.chipIconTint = ColorStateList.valueOf(
            if (preset == null) cfg.fixedColour
            else MaterialColors.getColor(customChip, com.google.android.material.R.attr.colorOnSurfaceVariant),
        )
        binding = false
    }

    /** Enables or disables [v] and everything in it; plain text and icons have no disabled look, so they fade. */
    private fun setTreeEnabled(v: View, on: Boolean) {
        v.isEnabled = on
        if (v is ViewGroup) v.children.forEach { setTreeEnabled(it, on) }
        else if (v !is Button && v !is EditText) v.alpha = if (on) 1f else DISABLED_ALPHA
    }

    private fun buildStatusRows() {
        statusRows.removeAllViews()
        addStatusRow(R.string.status_listener, Status.listenerGranted(this)) {
            open(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(this, LightListenerService::class.java).flattenToString(),
            ))
        }
        // Switched, the service is off whenever this screen can be seen: that's as it should be
        val switching = Status.switchGranted(this)
        addStatusRow(
            R.string.status_accessibility, switching || Status.accessibilityEnabled(this),
            okSummary = if (switching) R.string.status_accessibility_auto else R.string.status_ok,
        ) {
            open(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        addStatusRow(R.string.status_battery, Status.batteryUnrestricted(this)) {
            // The request dialog closes at once when we're already unrestricted, so show App info instead
            val action = if (Status.batteryUnrestricted(this)) Settings.ACTION_APPLICATION_DETAILS_SETTINGS
                else Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
            open(Intent(action, Uri.parse("package:$packageName")))
        }
        val oneUi = OneUi.active(this)
        val aodWarning = when (OneUi.aod(this)) {
            OneUi.Aod.TAP_TO_SHOW -> R.string.status_aod_tap_to_show
            OneUi.Aod.SCHEDULED -> R.string.status_aod_scheduled
            else -> null
        }
        // The toggle's page moves between versions (Lock screen on 12, Display itself on 16+); Display covers both.
        // No public intent opens One UI's Lock screen and AOD page, so there it's Settings and the hint names the way.
        addStatusRow(
            R.string.status_aod, Status.aodEnabled(this), R.string.status_aod_needed,
            if (oneUi) R.string.status_unknown_oneui else R.string.status_unknown, aodWarning,
        ) {
            open(Intent(if (oneUi) Settings.ACTION_SETTINGS else Settings.ACTION_DISPLAY_SETTINGS))
        }
        // Optional, so last
        addStatusRow(
            R.string.status_switch, switching, warning = if (switching) null else R.string.status_switch_warning, optional = true,
        ) {
            grantSwitch()
        }
    }

    /** WRITE_SECURE_SETTINGS through Shizuku, once; when that can't be done, the adb command that does the same. */
    private fun grantSwitch() {
        if (Status.switchGranted(this)) return switchMessage(getString(R.string.switch_granted_already))
        val adb = "adb shell pm grant --user ${ShizukuGrant.userId()} $packageName ${Manifest.permission.WRITE_SECURE_SETTINGS}"
        val app = applicationContext
        ShizukuGrant.grant(this, Manifest.permission.WRITE_SECURE_SETTINGS) { result, error ->
            // The screen was on when this was asked for: switch the service off now, not at the next unlock, and
            // whether or not this screen is still there
            if (result == ShizukuGrant.Result.GRANTED) OverlaySwitch(app).set(false)
            if (isDestroyed || isFinishing) return@grant
            when (result) {
                ShizukuGrant.Result.GRANTED -> {
                    buildStatusRows()
                    syncControls()
                    Snackbar.make(findViewById(R.id.root), R.string.switch_granted, Snackbar.LENGTH_LONG).show()
                }
                ShizukuGrant.Result.NOT_RUNNING -> switchMessage(getString(R.string.switch_shizuku_not_running, adb))
                ShizukuGrant.Result.TOO_OLD -> switchMessage(getString(R.string.switch_shizuku_too_old))
                ShizukuGrant.Result.DENIED -> switchMessage(getString(R.string.switch_shizuku_denied))
                ShizukuGrant.Result.FAILED -> switchMessage(getString(R.string.switch_failed, error ?: "?", adb))
                // A tap while the last one is still being answered
                ShizukuGrant.Result.BUSY -> {}
            }
        }
    }

    private fun switchMessage(text: String) {
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.status_switch)
            .setMessage(text)
            .setPositiveButton(android.R.string.ok, null)
            .show()
        // The adb command can be copied
        dialog.findViewById<TextView>(android.R.id.message)?.setTextIsSelectable(true)
    }

    /**
     * [unknownWarning] is a red line under the summary while [ok] is unknown; [warning] one whatever [ok] is.
     * [unknownSummary] and [okSummary] replace the generic summaries. An [optional] row that's off is grey, not red:
     * nothing is wrong, and its warning reads as a hint.
     */
    private fun addStatusRow(
        title: Int,
        ok: Boolean?,
        unknownWarning: Int? = null,
        unknownSummary: Int = R.string.status_unknown,
        warning: Int? = null,
        okSummary: Int = R.string.status_ok,
        optional: Boolean = false,
        onClick: () -> Unit,
    ) {
        val row = layoutInflater.inflate(R.layout.item_status, statusRows, false)
        val calm = optional && ok != true
        row.findViewById<TextView>(R.id.title).setText(title)
        row.findViewById<TextView>(R.id.summary).setText(
            when (ok) {
                true -> okSummary
                false -> if (optional) R.string.status_optional_off else R.string.status_missing
                null -> unknownSummary
            }
        )
        (warning ?: unknownWarning?.takeIf { ok == null })?.let {
            row.findViewById<TextView>(R.id.warning).apply {
                setText(it)
                visibility = View.VISIBLE
                if (calm) setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant))
            }
        }
        row.findViewById<ImageView>(R.id.icon).apply {
            setImageResource(
                when {
                    ok == true -> R.drawable.ic_status_ok
                    calm -> R.drawable.ic_status_optional
                    else -> R.drawable.ic_status_missing
                }
            )
            imageTintList = ColorStateList.valueOf(
                MaterialColors.getColor(
                    this,
                    when {
                        ok == true -> androidx.appcompat.R.attr.colorPrimary
                        calm -> com.google.android.material.R.attr.colorOnSurfaceVariant
                        else -> androidx.appcompat.R.attr.colorError
                    },
                )
            )
        }
        row.setOnClickListener { onClick() }
        statusRows.addView(row)
    }

    private fun open(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            // Fallbacks for settings pages that don't exist on this build
            val fallback = when (intent.action) {
                Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS -> Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
                else -> Settings.ACTION_SETTINGS
            }
            startActivity(Intent(fallback))
        }
    }
}
