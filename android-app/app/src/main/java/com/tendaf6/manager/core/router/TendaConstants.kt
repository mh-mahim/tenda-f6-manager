package com.tendaf6.manager.core.router

object TendaConstants {
    const val DEFAULT_ROUTER_IP = "192.168.0.1"
    const val MIN_REQUEST_GAP_MS = 400L
    const val CONNECT_TIMEOUT_SEC = 4L
    const val READ_TIMEOUT_SEC = 8L

    // Firmware hard caps (verified in js/net-control.js, js/advanced.js, js/parental-controls.js)
    const val MAX_BLACKLIST_DEVICES = 10
    const val MAX_WHITELIST_DEVICES = 20
    const val MAX_QOS_LIMITED_DEVICES = 20
    const val MAX_STATIC_IP_BINDINGS = 20
    const val MAX_PORT_FORWARD_RULES = 16
    const val MAX_PARENT_CONTROL_DEVICES = 10
    const val MAX_PARENT_URL_RULES = 32

    // Bandwidth limit magic values
    const val NO_LIMIT_VALUE = 38528
    const val NO_LIMIT_THRESHOLD = 38401
    const val MAX_MANUAL_LIMIT_KBPS = 38400

    // Router endpoints
    const val MODULES_HOME = "loginAuth,wifiRelay,hasNewSoftVersion"
    const val MODULES_WIZARD = "lanCfg,wanDetection,wanBasicCfg,isWifiClients,wifiBasicCfg"
    const val MODULES_STATUS = "internetStatus,deviceStatistics,systemInfo,wanAdvCfg,wifiRelay,wifiBasicCfg,sysTime"
    const val MODULES_QOS = "localhost,onlineList,macFilter"
    const val MODULES_WIFI = "wifiEn,wifiBasicCfg,wifiAdvCfg,wifiPower,wifiTime,wifiWPS,multiSSID"
    const val MODULES_WAN = "wifiEn,wifiRelay,lanCfg,wanBasicCfg,wanAdvCfg,internetStatus"
    const val MODULES_PARENT_CTRL = "parentCtrlList,parentAccessCtrl"
    const val MODULES_NAT = "staticIPList,portList,ddns,dmz,ping,upnp,lanCfg,macFilter,localhost,wifiRelay,onlineList,apIsolation"
    const val MODULES_SYSTOOLS = "loginAuth,wanAdvCfg,lanCfg,softWare,wifiRelay,sysTime,remoteWeb,isWifiClients,systemInfo,hasNewSoftVersion"

    val STATUS_MESSAGES = mapOf(
        "0101" to "WAN port disconnected. Connect an Ethernet cable.",
        "0102" to "Disconnected",
        "0103" to "Connecting... Detecting Internet...",
        "0104" to "Connected... Accessing Internet...",
        "0105" to "Internet is inaccessible. Contact your ISP.",
        "0106" to "Connected",
        "0201" to "WAN port disconnected. Connect an Ethernet cable.",
        "0202" to "Disconnected",
        "0203" to "Connecting... Detecting Internet...",
        "0204" to "Connected... Accessing Internet...",
        "0205" to "IP obtained but Internet is inaccessible. Try MAC clone or contact ISP.",
        "0206" to "Connected",
        "0207" to "IP conflict. Change the LAN IP address.",
        "0208" to "No response from remote server. Contact your ISP.",
        "0301" to "WAN port disconnected. Connect an Ethernet cable.",
        "0302" to "Disconnected",
        "0303" to "Checking PPPoE username and password...",
        "0304" to "Dial-up succeeded. Accessing Internet...",
        "0305" to "Dial-up succeeded but Internet is inaccessible.",
        "0306" to "Connected",
        "0307" to "PPPoE authentication failed. Check username/password.",
        "0308" to "No response from PPPoE server. Contact your ISP.",
        "1102" to "No hotspot found",
        "1103" to "Bridging in WISP mode...",
        "1104" to "Bridged in WISP mode. Accessing Internet...",
        "1105" to "WISP bridged but Internet inaccessible.",
        "1106" to "Connected (WISP)",
        "1107" to "Upstream Wi-Fi password is incorrect.",
        "1202" to "No hotspot found",
        "1203" to "Bridging in WISP mode...",
        "1204" to "Bridged in WISP mode. Accessing Internet...",
        "1205" to "IP obtained but Internet inaccessible.",
        "1206" to "Connected (WISP)",
        "1207" to "IP conflict. Change LAN IP address.",
        "1208" to "No response from remote server.",
        "1209" to "Upstream Wi-Fi password is incorrect.",
        "1302" to "No hotspot found",
        "1303" to "Checking PPPoE credentials...",
        "1304" to "Dial-up succeeded. Accessing Internet...",
        "1305" to "Dial-up succeeded but Internet inaccessible.",
        "1306" to "Connected (WISP PPPoE)",
        "1307" to "PPPoE authentication failed.",
        "1308" to "No response from remote server.",
        "1309" to "Upstream Wi-Fi password is incorrect.",
        "2102" to "No signal",
        "2103" to "Bridging in Universal Repeater mode...",
        "2104" to "Bridged (Universal Repeater)",
        "2202" to "No signal",
        "2203" to "Bridging in Universal Repeater mode...",
        "2204" to "Bridged (Universal Repeater)",
        "2302" to "No signal",
        "2303" to "Bridging in Universal Repeater mode...",
        "2304" to "Bridged (Universal Repeater)",
        "2107" to "Upstream Wi-Fi password is incorrect.",
        "2209" to "Upstream Wi-Fi password is incorrect.",
        "2309" to "Upstream Wi-Fi password is incorrect.",
        "4102" to "Connection failure (AP)",
        "4104" to "Connected (AP)",
        "4202" to "Connection failure (AP)",
        "4204" to "Connected (AP)",
        "4302" to "Connection failure (AP)",
        "4304" to "Connected (AP)",
    )

    val TIME_ZONES: List<TimeZoneOption> = listOf(
        TimeZoneOption("0", "(GMT-12:00) West of International Date Line"),
        TimeZoneOption("1", "(GMT-11:00) Midway Island, Samoa"),
        TimeZoneOption("2", "(GMT-10:00) Hawaii, Honolulu"),
        TimeZoneOption("3", "(GMT-09:00) Alaska"),
        TimeZoneOption("4", "(GMT-08:00) Pacific Time"),
        TimeZoneOption("5", "(GMT-07:00) Mountain Time"),
        TimeZoneOption("6", "(GMT-07:00) Chihuahua, La Paz, Mazatlan"),
        TimeZoneOption("7", "(GMT-07:00) Arizona"),
        TimeZoneOption("8", "(GMT-06:00) Central Time"),
        TimeZoneOption("9", "(GMT-06:00) Guadalajara, Mexico City"),
        TimeZoneOption("10", "(GMT-05:00) Eastern Time"),
        TimeZoneOption("11", "(GMT-05:00) Indiana"),
        TimeZoneOption("12", "(GMT-05:00) Bogota, Lima, Quito"),
        TimeZoneOption("13", "(GMT-04:30) Caracas, La Paz"),
        TimeZoneOption("14", "(GMT-04:00) Atlantic Time"),
        TimeZoneOption("15", "(GMT-04:00) Manaus"),
        TimeZoneOption("16", "(GMT-03:30) Newfoundland and Labrador"),
        TimeZoneOption("17", "(GMT-03:00) Brasilia"),
        TimeZoneOption("18", "(GMT-03:00) Greenland"),
        TimeZoneOption("19", "(GMT-03:00) Buenos Aires, Georgetown"),
        TimeZoneOption("20", "(GMT-02:00) Mid-Atlantic"),
        TimeZoneOption("21", "(GMT-01:00) Azores"),
        TimeZoneOption("22", "(GMT-01:00) Cape Verde Islands"),
        TimeZoneOption("23", "(GMT) Greenwich Mean Time"),
        TimeZoneOption("24", "(GMT) Casablanca, Monrovia"),
        TimeZoneOption("25", "(GMT+01:00) Belgrade, Budapest, Prague"),
        TimeZoneOption("26", "(GMT+01:00) Sarajevo, Skopje, Warsaw"),
        TimeZoneOption("27", "(GMT+01:00) Brussels, Copenhagen, Madrid, Paris"),
        TimeZoneOption("28", "(GMT+01:00) West Africa"),
        TimeZoneOption("29", "(GMT+01:00) Amsterdam, Berlin, Rome, Vienna"),
        TimeZoneOption("30", "(GMT+02:00) Athens, Bucharest, Istanbul"),
        TimeZoneOption("31", "(GMT+02:00) Minsk"),
        TimeZoneOption("32", "(GMT+02:00) Cairo"),
        TimeZoneOption("33", "(GMT+02:00) Helsinki, Kyiv, Riga, Sofia"),
        TimeZoneOption("34", "(GMT+02:00) Jerusalem"),
        TimeZoneOption("35", "(GMT+02:00) Windhoek"),
        TimeZoneOption("36", "(GMT+02:00) Harare, Pretoria"),
        TimeZoneOption("37", "(GMT+03:00) Moscow, St. Petersburg"),
        TimeZoneOption("38", "(GMT+03:00) Kuwait, Riyadh"),
        TimeZoneOption("39", "(GMT+03:00) Baghdad"),
        TimeZoneOption("40", "(GMT+03:00) Nairobi"),
        TimeZoneOption("41", "(GMT+03:30) Tehran"),
        TimeZoneOption("42", "(GMT+04:00) Abu Dhabi, Muscat"),
        TimeZoneOption("43", "(GMT+04:00) Baku"),
        TimeZoneOption("44", "(GMT+04:00) Yerevan"),
        TimeZoneOption("45", "(GMT+04:00) Tbilisi"),
        TimeZoneOption("46", "(GMT+04:30) Kabul"),
        TimeZoneOption("47", "(GMT+05:00) Islamabad, Karachi, Tashkent"),
        TimeZoneOption("48", "(GMT+05:00) Yekaterinburg"),
        TimeZoneOption("49", "(GMT+05:30) Chennai, Kolkata, Mumbai, New Delhi"),
        TimeZoneOption("50", "(GMT+05:45) Kathmandu"),
        TimeZoneOption("51", "(GMT+06:00) Astana, Dhaka"),
        TimeZoneOption("52", "(GMT+06:00) Almaty, Novosibirsk"),
        TimeZoneOption("53", "(GMT+06:00) Colombo"),
        TimeZoneOption("54", "(GMT+06:30) Yangon"),
        TimeZoneOption("55", "(GMT+07:00) Krasnoyarsk"),
        TimeZoneOption("56", "(GMT+07:00) Bangkok, Hanoi, Jakarta"),
        TimeZoneOption("57", "(GMT+08:00) Beijing, Chongqing, Hong Kong"),
        TimeZoneOption("58", "(GMT+08:00) Irkutsk, Ulaanbaatar"),
        TimeZoneOption("59", "(GMT+08:00) Kuala Lumpur, Singapore"),
        TimeZoneOption("60", "(GMT+08:00) Perth"),
        TimeZoneOption("61", "(GMT+09:00) Yakutsk"),
        TimeZoneOption("62", "(GMT+09:00) Osaka, Sapporo, Tokyo"),
        TimeZoneOption("63", "(GMT+09:00) Seoul"),
        TimeZoneOption("64", "(GMT+09:30) Darwin"),
        TimeZoneOption("65", "(GMT+09:30) Adelaide"),
        TimeZoneOption("66", "(GMT+10:00) Brisbane"),
        TimeZoneOption("67", "(GMT+10:00) Canberra, Melbourne, Sydney"),
        TimeZoneOption("68", "(GMT+10:00) Guam, Port Moresby"),
        TimeZoneOption("69", "(GMT+10:00) Vladivostok"),
        TimeZoneOption("70", "(GMT+10:00) Hobart"),
        TimeZoneOption("71", "(GMT+11:00) Magadan, Solomon Islands"),
        TimeZoneOption("72", "(GMT+12:00) Fiji, Kamchatka, Marshall Islands"),
        TimeZoneOption("73", "(GMT+12:00) Auckland, Wellington"),
        TimeZoneOption("74", "(GMT+13:00) Nuku'alofa"),
    )
}
