package org.dsh.d75settings.domain

/**
 * Approved phone-side taxonomy for the TH-D75 settings app.
 *
 * Section re-cut + order from PLAN-D75-ANDROID.md §1; subgroup order/labels from the
 * approved UI prototype (d75-ui-emulator.html SUBORDER). Generated from catalog.json —
 * do not hand-edit; regenerate if the upstream catalog or prototype order changes.
 */
object Taxonomy {

    enum class Section(val id: String, val title: String, val virtual: Boolean = false) {
        FAVORITES("favorites", "Favorites", true),
        APRS("aprs", "APRS"),
        DV("dv", "D-STAR / DV"),
        GPS("gps", "GPS"),
        RADIO("radio", "Radio Basics"),
        AUDIO("audio", "Audio"),
        DISPLAY("display", "Display"),
        CONNECTIONS("connections", "Connections"),
    }

    /** Approved default section order; Favorites stays pinned on top. */
    val defaultOrder: List<Section> = listOf(
        Section.FAVORITES, Section.APRS, Section.DV, Section.GPS,
        Section.RADIO, Section.AUDIO, Section.DISPLAY, Section.CONNECTIONS,
    )

    private val categoryToSection: Map<String, Section> = mapOf(
        "aprs" to Section.APRS,
        "dv" to Section.DV,
        "gps" to Section.GPS,
        "radio" to Section.RADIO,
        "audio" to Section.AUDIO,
        "display" to Section.DISPLAY,
        "interfaces" to Section.CONNECTIONS,
        "bluetooth" to Section.CONNECTIONS,
        "other" to Section.CONNECTIONS,
    )

    /**
     * Maps a raw catalog category (+ id) to a phone section.
     * Plan §1: menu 312 (dv.AutoReply) lives in the raw `radio` category but belongs
     * to the D-STAR / DV section on the phone.
     */
    fun sectionOf(category: String, id: String): Section {
        if (id == "dv.AutoReply") return Section.DV
        return categoryToSection[category] ?: Section.RADIO
    }

    data class Subgroup(val name: String, val ids: List<String>)

    /** In-section subgroup order (most-used first), from the approved prototype. */
    val subOrder: Map<Section, List<Subgroup>> = mapOf(
        Section.APRS to listOf(
            Subgroup("Identity & Beacon Control", listOf("aprs.MyCallsign", "aprs.AprsKey", "aprs.Frequency", "aprs.Ptt", "aprs.BeaconType")),
            Subgroup("Beacons", listOf("aprs.BeaconTxMethod", "aprs.BeaconTxInterval", "aprs.BeaconTxDecay", "aprs.BeaconTxProportion", "aprs.BeaconSpeedOff", "aprs.BeaconAltitudeOff", "aprs.ObjectUsedNo")),
            Subgroup("Position & Icons", listOf("aprs.IconNavitra", "aprs.IconSymbol", "aprs.IconTableOverlay", "aprs.PositionComment", "aprs.StatusTextSelect")),
            Subgroup("Packet Paths", listOf("aprs.PacketPathType", "aprs.PacketPathNewNHops", "aprs.PacketPathNewNWide11", "aprs.PacketPathAbbr", "aprs.PacketPathRelayHops", "aprs.PacketPathRelayRelay", "aprs.PacketPathRegionHops", "aprs.PacketPathOthers", "aprs.PacketPathOthers2", "aprs.PacketPathOthers3")),
            Subgroup("QSY / Status Text", listOf("aprs.QsyInStatus", "aprs.QsyToneNarrow", "aprs.QsyShiftOffset", "aprs.QsyLimit")),
            Subgroup("Speeds & Rates", listOf("aprs.HiSpeedSpeed", "aprs.LowSpeedSpeed", "aprs.SlowRateTime", "aprs.FastRateTime", "aprs.TurnAngleDeg", "aprs.TurnSlopeDegSpeed", "aprs.TurnTimeTime")),
            Subgroup("TNC & Data Link", listOf("aprs.TncDataSpeed", "aprs.TncDataBand", "aprs.TncDcdSense", "aprs.TncTxDelay")),
            Subgroup("Filters", listOf("aprs.FilterPositionLimit", "aprs.FilterType_1Way", "aprs.FilterType_Digipeater", "aprs.FilterType_Mobile", "aprs.FilterType_Navitra", "aprs.FilterType_Object", "aprs.FilterType_Others", "aprs.FilterType_Weather")),
            Subgroup("Digipeat & UI Frames", listOf("aprs.DigipeatMyCallsign", "aprs.UIcheck", "aprs.UIdigipeat", "aprs.UIdigiAliases", "aprs.UIflood", "aprs.UIfloodAliases", "aprs.UIfloodSubstitution", "aprs.UItrace", "aprs.UItraceAliases")),
            Subgroup("Auto Reply", listOf("aprs.AutoReplyOnOff", "aprs.AutoReplyTargetCall", "aprs.AutoReplyDelayTime", "aprs.AutoReplyMessage")),
            Subgroup("Waypoints", listOf("aprs.WaypointFormat", "aprs.WaypointLength", "aprs.WaypointOutput")),
            Subgroup("Alerts / Beeps / Voice", listOf("aprs.RxBeepType", "aprs.TxBeepOnOff", "aprs.SpecialCall", "aprs.InterruptDisplayArea", "aprs.InterruptDisplayTime", "aprs.AprsVoice", "aprs.VoiceAlertOnOff", "aprs.VoiceAlertToneNo")),
            Subgroup("Messages & Groups", listOf("aprs.MessageGroup", "aprs.BulletinGroup", "aprs.NavitraGroupCode", "aprs.NavitraGroupModeOnOff", "aprs.NavitraMessageSelect", "aprs.CursorControl")),
            Subgroup("PC & Network Output", listOf("aprs.PcOutput", "aprs.NetworkType", "aprs.AltnetAddress")),
        ),
        Section.DV to listOf(
            Subgroup("TX/RX Behaviour", listOf("dv.AutoReplyTimingTxRx", "dv.DataTxEndTimingTxRx", "dv.DirectReplyTxRx", "dv.MyDvMessageSelect", "dv.EmrVolumeLevelTxRx", "dv.RxAfcTxRx", "dv.FmAutoDetOnDvTxRx", "dv.DataFrameOutputTxRx")),
            Subgroup("GPS Data on Air", listOf("dv.GpsInfoInFrameGpsDataTx", "dv.SentenceGpsDataTx_Aprs", "dv.SentenceGpsDataTx_Gpgga", "dv.SentenceGpsDataTx_Gpgll", "dv.SentenceGpsDataTx_Gpgsa", "dv.SentenceGpsDataTx_Gpgsv", "dv.SentenceGpsDataTx_Gprmc", "dv.SentenceGpsDataTx_Gpvtg", "dv.AutoTxGpsDataTx")),
            Subgroup("RX Notifications", listOf("dv.DisplayMethodRxNotification", "dv.SingleDisplaySizeRxNotification", "dv.DualDisplaySizeRxNotification", "dv.DisplayHoldTimeRxNotification", "dv.CallsignAnnounceRxNotification", "dv.StandbyBeepRxNotification")),
            Subgroup("DV Gateway", listOf("dv.DvGatewayModeDvGateway", "dv.MyCallsignSelectDvGateway", "dv.RPT1DvGateway", "dv.RPT2DvGateway", "dv.DeviceNameDvGateway")),
            Subgroup("DV Auto Reply", listOf("dv.AutoReply")),
        ),
        Section.GPS to listOf(
            Subgroup("GPS & Position", listOf("gps.BuiltInGps", "gps.MyPositionSelect", "gps.PositionAmbiguity", "gps.OperatingMode", "gps.BatterySaver")),
            Subgroup("NMEA Output", listOf("gps.PcOutput", "gps.Sentence_Gprmc", "gps.Sentence_Gpgga", "gps.Sentence_Gpgll", "gps.Sentence_Gpgsa", "gps.Sentence_Gpgsv", "gps.Sentence_Gpvtg")),
            Subgroup("Track Log", listOf("gps.TrackLog", "gps.RecodeMethod", "gps.Interval", "gps.Distance")),
        ),
        Section.RADIO to listOf(
            Subgroup("Transmit & Safety", listOf("radio.TxInhibit", "radio.TimeOutTimer", "radio.MicSensitivity", "radio.TxHold1750Hz", "radio.TxMonitor", "radio.DetectOutput", "radio.AutoOffset", "radio.CallKey")),
            Subgroup("Scan", listOf("radio.ScanResumeAnalog", "radio.ScanResumeDigital", "radio.TimeRestart", "radio.CarrierRestart", "radio.PriorityScan", "radio.ScanAutoBacklight", "radio.AutoWeatherScan")),
            Subgroup("Signal & Tone", listOf("radio.BeatShift", "radio.SsbHighCut", "radio.AmHighCut", "radio.CwWidth", "radio.CwPitchFreq", "radio.CwReverse", "radio.BarAntenna", "radio.WxAlert")),
            Subgroup("VOX", listOf("radio.Vox", "radio.VoxGain", "radio.VoxDelay", "radio.VoxTxOnBusy")),
            Subgroup("DTMF", listOf("radio.DtmfSpeed", "radio.DtmfPauseTime", "radio.DtmfTxHold")),
            Subgroup("Recall & Group Links", listOf("radio.RecallMethod", "radio.GroupLink0", "radio.GroupLink1", "radio.GroupLink2", "radio.GroupLink3", "radio.GroupLink4", "radio.GroupLink5", "radio.GroupLink6", "radio.GroupLink7", "radio.GroupLink8", "radio.GroupLink9", "radio.GroupLink10", "radio.GroupLink11", "radio.GroupLink12", "radio.GroupLink13", "radio.GroupLink14", "radio.GroupLink15", "radio.GroupLink16", "radio.GroupLink17", "radio.GroupLink18", "radio.GroupLink19", "radio.GroupLink20", "radio.GroupLink21", "radio.GroupLink22", "radio.GroupLink23", "radio.GroupLink24", "radio.GroupLink25", "radio.GroupLink26", "radio.GroupLink27", "radio.GroupLink28", "radio.GroupLink29")),
            Subgroup("FM Radio & Misc", listOf("radio.FmRadioMode", "radio.LedControl_FmRadio", "radio.LedControl_Receive", "radio.QsoLog", "radio.RecordingBand", "radio.AutoMuteRetTime")),
            Subgroup("Power & Battery", listOf("radio.BatterySaver", "radio.AutoPowerOff", "radio.Charging")),
            Subgroup("Keys / PF / Remote", listOf("radio.Pf1PfKey", "radio.Pf2PfKey", "radio.Pf1Mic", "radio.Pf2Mic", "radio.Pf3Mic", "radio.MicKeys", "radio.RemoteContorolCode")),
            Subgroup("Key Lock", listOf("radio.KeyLockTypeFrequencyLock", "radio.KeyLockTypeKeyLock", "radio.VolumeLockOnOff", "radio.CursorShift", "radio.DtmfKeys")),
            Subgroup("Units & Readouts", listOf("radio.SpeedDistance", "radio.AltitudeRain", "radio.Temperature", "radio.LatitudeLongitude", "radio.GridSquareFormat")),
            Subgroup("Time & Language", listOf("radio.TimeZone", "radio.Language")),
        ),
        Section.AUDIO to listOf(
            Subgroup("Tone & Voice Prompts", listOf("radio.Beep", "radio.BeepVolume", "radio.VoiceAnnounce", "radio.VoiceAnnounceVolume", "radio.VoiceGuidanceSpeed", "radio.CallsignReadout", "radio.Balance")),
            Subgroup("Equalizers", listOf("radio.RxEqualizer", "radio.TxEqualizerFmNfm", "radio.TxEqualizerDv", "radio.RxEqLevel04", "radio.RxEqLevel08", "radio.RxEqLevel16", "radio.RxEqLevel32", "radio.RxEqLevel64", "radio.TxEqLevel04", "radio.TxEqLevel08", "radio.TxEqLevel16", "radio.TxEqLevel32")),
        ),
        Section.DISPLAY to listOf(
            Subgroup("Backlight & Brightness", listOf("radio.BacklightControl", "radio.BacklightTimer", "radio.LcdBrightness", "radio.InfoBacklight")),
            Subgroup("Colors & Meters", listOf("radio.BackgroundColor", "radio.MeterType", "radio.SingleBandDisplay")),
            Subgroup("Power-on Message", listOf("radio.PowerOnMessage")),
        ),
        Section.CONNECTIONS to listOf(
            Subgroup("Data Interfaces", listOf("radio.UsbFunction", "radio.PcOutputInterfaceGps", "radio.PcOutputInterfaceAprs", "radio.KissModeInterface", "radio.DigitalModeInterface", "radio.DvGatewayInterface")),
            Subgroup("Bluetooth", listOf("radio.BluetoothOnOff", "radio.BluetoothDeviceName", "radio.BluetoothAutoConnect")),
            Subgroup("Audio Jack & USB Audio", listOf("radio.EarphoneAntenna", "radio.UsbAudioOutLevel")),
        ),
    )

    private val subgroupIndex: Map<String, String> by lazy {
        buildMap {
            for (groups in subOrder.values)
                for (g in groups)
                    for (id in g.ids) put(id, g.name)
        }
    }

    /** Sub-group label for a setting id, or null if ungrouped. */
    fun subgroupOf(id: String): String? = subgroupIndex[id]
}
