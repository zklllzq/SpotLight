package com.xmankevin.lightspot.data.tts

/**
 * TTS 前向最大匹配词典：英文/缩写优先按整词替换为中文念法；
 * 中文词条用于「分词」级最长匹配（避免短词抢占长词），可逐步扩充。
 */
internal object TtsLexicon {

    /**
     * 系统 TTS 能直接读常见英文缩写；整词替换成中文念法会导致字幕存成「诶艾」且听感怪异。
     * 仅作用于 [applyLexicon] 的 skipKeys 分支。
     */
    val lexiconKeysSkippedForSystemTts: Set<String> = setOf(
        "ai", "api", "agi", "llm",
    )

    /**
     * 按 key 长度降序排列，保证「OpenAI」优先于「AI」等前缀。
     */
    private val entries: List<Pair<String, String>> = buildList {
        // 英文与技术（念法偏播客/口播习惯，可按需调整）
        // 热门 AI / 工具品牌（口播常用念法，便于系统 TTS 连贯）
        add("perplexity" to "佩普勒克西蒂")
        add("anthropic" to "安瑟罗皮克")
        add("deepseek" to "迪普斯克")
        add("midjourney" to "米德卓尼")
        add("copilot" to "考匹勒特")
        add("gemini" to "杰米尼")
        add("claude" to "克劳德")
        add("dall-e" to "达利")
        add("dalle" to "达利")
        add("chatgpt" to "恰特吉皮提")
        add("gpt-4o" to "吉皮提四欧")
        add("gpt-4" to "吉皮提四")
        add("gpt-3" to "吉皮提三")
        add("gpt" to "吉皮提")
        add("openai" to "欧喷诶艾")
        add("github" to "吉特哈布")
        add("android" to "安卓")
        add("ios" to "爱欧艾斯")
        add("iphone" to "爱疯")
        add("ipad" to "爱拍")
        add("windows" to "温兜斯")
        add("linux" to "利尼克斯")
        add("kubernetes" to "酷八耐提斯")
        add("docker" to "道克")
        add("ubuntu" to "乌班图")
        add("debian" to "黛比安")
        add("typescript" to "泰普斯克瑞普特")
        add("javascript" to "爪哇斯克瑞普特")
        add("python" to "派森")
        add("kotlin" to "扣特林")
        add("rust" to "拉斯特")
        add("golang" to "勾浪")
        add("http" to "艾尺提提皮")
        add("https" to "艾尺提提皮艾斯")
        add("www" to "达布留达布留达布留")
        add("api" to "诶批艾")
        add("sdk" to "艾斯迪凯")
        add("cpu" to "西批优")
        add("gpu" to "吉批优")
        add("npu" to "恩批优")
        add("tpu" to "提批优")
        add("ram" to "艾艾姆")
        add("ssd" to "艾斯艾斯迪")
        add("hdd" to "艾尺迪迪")
        add("usb" to "优艾斯比")
        add("wifi" to "歪坏")
        add("wi-fi" to "歪坏")
        add("pdf" to "皮迪艾弗")
        add("html" to "艾尺提艾姆艾勒")
        add("css" to "西艾斯艾斯")
        add("sql" to "艾斯丘艾勒")
        add("json" to "杰森")
        add("xml" to "艾克斯艾姆艾勒")
        add("yaml" to "雅姆艾勒")
        add("url" to "优艾耳艾勒")
        add("uri" to "优艾艾")
        add("dns" to "迪恩艾斯")
        add("ip" to "艾皮")
        add("ipv4" to "艾皮维四")
        add("ipv6" to "艾皮维六")
        add("vpn" to "维皮恩")
        add("nas" to "恩诶艾斯")
        add("llm" to "艾勒艾勒艾姆")
        add("ai" to "诶艾")
        add("agi" to "诶吉艾")
        add("nlp" to "恩艾勒皮")
        add("cv" to "西维")
        add("ocr" to "欧西艾耳")
        add("tts" to "提提艾斯")
        add("asr" to "诶艾斯艾耳")
        add("cuda" to "酷达")
        add("opencl" to "欧喷西艾勒")
        add("vulkan" to "乌尔肯")
        add("opengl" to "欧喷吉艾勒")
        add("directx" to "迪瑞艾克提艾克斯")
        add("metal" to "麦透")
        add("nvidia" to "恩维迪亚")
        add("amd" to "诶艾姆迪")
        add("intel" to "因特尔")
        add("google" to "古狗")
        add("microsoft" to "麦克罗索夫特")
        add("amazon" to "亚马逊")
        add("meta" to "梅塔")
        add("facebook" to "脸书")
        add("twitter" to "推特")
        add("youtube" to "油土鳖")
        add("tiktok" to "踢克托克")
        add("linkedin" to "林克丁")
        add("reddit" to "瑞迪特")
        add("stackoverflow" to "斯塔克欧沃弗洛")
        add("huggingface" to "哈格英法斯")
        add("transformer" to "川斯佛默")
        add("bert" to "伯特")
        add("diffusion" to "迪夫尤真")
        add("gan" to "吉诶恩")
        add("cnn" to "西恩恩")
        add("rnn" to "艾耳恩恩")
        add("lstm" to "艾勒艾斯提艾姆")
        add("reinforcement" to "瑞因佛斯门特")
        add("sft" to "艾斯艾弗提")
        add("dpo" to "迪皮欧")
        add("rlhf" to "艾耳艾尺艾弗")
        add("rag" to "艾吉")
        add("moe" to "艾姆欧伊")
        // 单位与量纲（长词优先；mahjong 避免 mah→毫安时误伤「麻将」）
        add("mahjong" to "麻将")
        add("kilowatt" to "千瓦")
        add("megawatt" to "兆瓦")
        add("gigabit" to "吉比特")
        add("megabit" to "兆比特")
        add("terabit" to "太比特")
        add("kilobit" to "千比特")
        add("tbps" to "太比特每秒")
        add("gbps" to "吉比特每秒")
        add("mbps" to "兆比特每秒")
        add("kbps" to "千比特每秒")
        add("kwh" to "千瓦时")
        add("mwh" to "兆瓦时")
        add("ghz" to "吉赫")
        add("mhz" to "兆赫")
        add("khz" to "千赫")
        add("hz" to "赫兹")
        add("mah" to "毫安时")
        add("tb" to "太字节")
        add("pb" to "拍字节")
        add("gb" to "吉字节")
        add("mb" to "兆字节")
        add("kb" to "千字节")
        add("nm" to "纳米")
        add("mm" to "毫米")
        add("cm" to "厘米")
        add("dm" to "分米")
        add("km" to "千米")
        add("kg" to "千克")
        add("mg" to "毫克")
        add("ml" to "毫升")
        add("db" to "分贝")
        add("dpi" to "迪皮艾")
        add("fps" to "艾弗皮艾斯")
        add("ppi" to "皮皮艾")
        add("npm" to "恩皮艾姆")
        add("bitrate" to "比特率")
        add("bit" to "比特")
        add("fp16" to "艾弗皮十六")
        add("fp32" to "艾弗皮三十二")
        add("bf16" to "比艾弗十六")
        add("int8" to "因提八")
        add("int4" to "因提四")
        add("onnx" to "欧恩艾克斯")
        add("mnn" to "艾姆恩恩")
        add("vits" to "维艾提艾斯")
        add("qnn" to "丘恩恩")
        // 中文词组（最长匹配分词占位：与原文相同，便于后续替换为多音字读音等）
        add("机器学习" to "机器学习")
        add("深度学习" to "深度学习")
        add("神经网络" to "神经网络")
        add("人工智能" to "人工智能")
        add("大语言模型" to "大语言模型")
        add("自然语言处理" to "自然语言处理")
        add("计算机视觉" to "计算机视觉")
        add("语音识别" to "语音识别")
        add("语音合成" to "语音合成")
        add("端侧推理" to "端侧推理")
        add("云端推理" to "云端推理")
        add("参数" to "参数")
        add("量化" to "量化")
        add("蒸馏" to "蒸馏")
        add("微调" to "微调")
        add("预训练" to "预训练")
        add("数据集" to "数据集")
        add("开源" to "开源")
        add("闭源" to "闭源")
    }.sortedWith(compareByDescending<Pair<String, String>> { it.first.length }.thenBy { it.first })

    fun applyLexicon(text: String, skipKeys: Set<String> = emptySet()): String {
        if (text.isEmpty()) return text
        val sb = StringBuilder(text.length + 32)
        var i = 0
        while (i < text.length) {
            var matched: Pair<String, String>? = null
            for ((key, reading) in entries) {
                if (key in skipKeys) continue
                if (matchesAt(text, i, key)) {
                    matched = key to reading
                    break
                }
            }
            if (matched != null) {
                sb.append(matched.second)
                i += matched.first.length
            } else {
                sb.append(text[i])
                i++
            }
        }
        return sb.toString()
    }

    private fun matchesAt(text: String, i: Int, key: String): Boolean {
        if (key.isEmpty() || i + key.length > text.length) return false
        for (k in key.indices) {
            val tc = text[i + k]
            val kc = key[k]
            if (kc.code < 128) {
                if (tc.lowercaseChar() != kc.lowercaseChar()) return false
            } else {
                if (tc != kc) return false
            }
        }
        return true
    }
}
