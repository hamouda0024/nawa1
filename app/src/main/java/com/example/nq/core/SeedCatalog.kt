package com.example.nq.core

import com.example.data.local.DialectEntity
import com.example.data.local.ExampleEntity
import com.example.data.local.KnowledgeEntity
import com.example.data.local.RuleEntity
import com.example.data.local.SkillEntity

object SeedCatalog {

    val defaultSkills: List<SkillEntity> = listOf(
        SkillEntity(
            name = "summarize_text",
            version = "1.2.0",
            description = "Extractive TextRank summarization for Arabic (MSA & Darija) and English text into key bullet points.",
            descriptionAr = "تلخيص استخراجي (TextRank) للنصوص العربية والدارجة والإنجليزية في نقاط رئيسية.",
            kind = "native",
            permissionsJson = "[]",
            inputSchemaJson = """{"type":"object","required":["text"],"properties":{"text":{"type":"string","minLength":10},"max_sentences":{"type":"integer","minimum":1,"maximum":8,"default":3}}}""",
            promptGuide = "Use when the user asks to summarize, condense, or extract key points from text."
        ),
        SkillEntity(
            name = "automation_rule",
            version = "1.0.0",
            description = "Parse and manage deterministic IF-THEN (إذا ← فعل) automation rules with conflict checking.",
            descriptionAr = "إنشاء وإدارة قواعد الأتمتة الحتمية (إذا ← فعل) مع فحص التعارض.",
            kind = "native",
            permissionsJson = "[]",
            inputSchemaJson = """{"type":"object","required":["raw_command"],"properties":{"raw_command":{"type":"string"},"trigger":{"type":"string"},"action":{"type":"string"}}}""",
            promptGuide = "Use when the user creates, lists, or toggles an automation rule (if/then, إذا/فافعل)."
        ),
        SkillEntity(
            name = "code_template",
            version = "1.1.0",
            description = "Generate clean Kotlin, Compose, Room, Python, or Markdown templates using Mustache variable substitution.",
            descriptionAr = "توليد قوالب كود ومستندات (Kotlin/Compose/Room/Python) مع تعبئة المتغيرات.",
            kind = "template",
            permissionsJson = "[]",
            inputSchemaJson = """{"type":"object","required":["template_id"],"properties":{"template_id":{"type":"string"},"vars":{"type":"object"}}}""",
            promptGuide = "Use when the user asks for a code snippet, screen template, DAO, ViewModel, or structured boilerplate."
        ),
        SkillEntity(
            name = "file_qa",
            version = "1.1.0",
            description = "Chunked local document retrieval (Arabic-normalized BM25 + TF-IDF) answering questions from uploaded files.",
            descriptionAr = "البحث والاسترجاع من الملفات العربية والإنجليزية المرفوعة والإجابة من المقاطع الأقرب.",
            kind = "native",
            permissionsJson = """["fs.read_picked"]""",
            inputSchemaJson = """{"type":"object","required":["query"],"properties":{"query":{"type":"string"},"top_k":{"type":"integer","default":3}}}""",
            promptGuide = "Use when the user asks about an attached or stored document/file."
        ),
        SkillEntity(
            name = "web_fetch",
            version = "1.0.0",
            description = "Fetch Wikipedia or web page summary ONLY when the user manually unlocks the Internet toggle.",
            descriptionAr = "جلب ملخص ويكيبيديا أو صفحة ويب عند تفعيل مفتاح الإنترنت يدوياً فقط.",
            kind = "native",
            permissionsJson = """["net.opt_in"]""",
            inputSchemaJson = """{"type":"object","required":["query_or_url"],"properties":{"query_or_url":{"type":"string"}}}""",
            promptGuide = "Use when the user explicitly requests live web info or Wikipedia lookup."
        ),
        SkillEntity(
            name = "feed_learn",
            version = "1.0.0",
            description = "Convert user teaching/feedback into a pending Example, Dialect mapping, Knowledge note, or Template skill.",
            descriptionAr = "تحويل تغذية المستخدم وتعليمه إلى مثال أو مصطلح دارجة أو معرفة أو مهارة مقترحة للموافقة.",
            kind = "native",
            permissionsJson = "[]",
            inputSchemaJson = """{"type":"object","required":["feedback"],"properties":{"feedback":{"type":"string"}}}""",
            promptGuide = "Use when the user teaches the agent a new word, rule, fact, or example."
        ),
        SkillEntity(
            name = "build_app_bundle",
            version = "1.0.0",
            description = "Generate an exportable feature development bundle (spec, Kotlin/Compose draft, tests, integration steps).",
            descriptionAr = "توليد حزمة تطوير متكاملة لميزة جديدة (مواصفات + مسودة كود Kotlin + اختبارات + خطوات دمج).",
            kind = "template",
            permissionsJson = "[]",
            inputSchemaJson = """{"type":"object","required":["feature_name"],"properties":{"feature_name":{"type":"string"},"description":{"type":"string"}}}""",
            promptGuide = "Use when the user asks to design or generate a new app feature bundle."
        )
    )

    val defaultDialects: List<DialectEntity> = listOf(
        DialectEntity(darijaTerm = "واش", msaEquivalent = "ماذا"),
        DialectEntity(darijaTerm = "علاش", msaEquivalent = "لماذا"),
        DialectEntity(darijaTerm = "كيفاش", msaEquivalent = "كيف"),
        DialectEntity(darijaTerm = "راهي", msaEquivalent = "هي"),
        DialectEntity(darijaTerm = "راهو", msaEquivalent = "هو"),
        DialectEntity(darijaTerm = "بزاف", msaEquivalent = "كثير"),
        DialectEntity(darijaTerm = "شحال", msaEquivalent = "كم"),
        DialectEntity(darijaTerm = "وين", msaEquivalent = "اين"),
        DialectEntity(darijaTerm = "وقتاش", msaEquivalent = "متى"),
        DialectEntity(darijaTerm = "دير", msaEquivalent = "افعل"),
        DialectEntity(darijaTerm = "ديرلي", msaEquivalent = "اصنع"),
        DialectEntity(darijaTerm = "لخصلي", msaEquivalent = "لخص"),
        DialectEntity(darijaTerm = "جيبلي", msaEquivalent = "احضر"),
        DialectEntity(darijaTerm = "وريني", msaEquivalent = "اعرض"),
        DialectEntity(darijaTerm = "فهمني", msaEquivalent = "اشرح"),
        DialectEntity(darijaTerm = "بغيت", msaEquivalent = "اريد"),
        DialectEntity(darijaTerm = "نحب", msaEquivalent = "اريد"),
        DialectEntity(darijaTerm = "شكون", msaEquivalent = "من"),
        DialectEntity(darijaTerm = "دوك", msaEquivalent = "الان"),
        DialectEntity(darijaTerm = "غدوة", msaEquivalent = "غدا"),
        DialectEntity(darijaTerm = "البارح", msaEquivalent = "امس"),
        DialectEntity(darijaTerm = "كاين", msaEquivalent = "يوجد"),
        DialectEntity(darijaTerm = "ماعنديش", msaEquivalent = "لا يوجد"),
        DialectEntity(darijaTerm = "سقسي", msaEquivalent = "اسال"),
        DialectEntity(darijaTerm = "تاع", msaEquivalent = "خاص"),
        DialectEntity(darijaTerm = "مليح", msaEquivalent = "جيد")
    )

    val defaultRules: List<RuleEntity> = listOf(
        RuleEntity(
            name = "حالة الخصوصية والنظام",
            triggerPattern = "حالة الخصوصية",
            normalizedTrigger = "حاله الخصوصيه",
            actionType = "RESPOND",
            actionPayload = "الوضع المحلي مفعّل بالكامل: لا تُرسل بياناتك لأي خادم خارجي. يمكنك التحقق من مفتاح الإنترنت في الشريط العلوي.",
            priority = 1,
            enabled = true,
            source = "builtin"
        ),
        RuleEntity(
            name = "Quick Privacy Check",
            triggerPattern = "privacy status",
            normalizedTrigger = "privacy status",
            actionType = "RESPOND",
            actionPayload = "Local-only execution active. Zero user text or files leave the device unless you manually flip the Internet switch ON.",
            priority = 2,
            enabled = true,
            source = "builtin"
        )
    )

    val defaultExamples: List<ExampleEntity> = listOf(
        ExampleEntity(utterance = "لخص هذا النص في نقاط", normalizedUtterance = "لخص هذا النص في نقاط", skillName = "summarize_text"),
        ExampleEntity(utterance = "لخصلي هاد المقال بزاف طويل", normalizedUtterance = "لخص هذا المقال كثير طويل", skillName = "summarize_text"),
        ExampleEntity(utterance = "Summarize the following article into 3 bullet points", normalizedUtterance = "summarize the following article into 3 bullet points", skillName = "summarize_text"),
        ExampleEntity(utterance = "إذا كتبت موعد فأضف تذكير اجتماع", normalizedUtterance = "اذا كتبت موعد فاضف تذكير اجتماع", skillName = "automation_rule"),
        ExampleEntity(utterance = "if I type status then show system report", normalizedUtterance = "if i type status then show system report", skillName = "automation_rule"),
        ExampleEntity(utterance = "اصنع قالب شاشة Compose جديدة", normalizedUtterance = "اصنع قالب شاشه compose جديده", skillName = "code_template"),
        ExampleEntity(utterance = "ديرلي كود Room DAO لجدول المهام", normalizedUtterance = "اصنع كود room dao لجدول المهام", skillName = "code_template"),
        ExampleEntity(utterance = "Generate a Kotlin ViewModel template", normalizedUtterance = "generate a kotlin viewmodel template", skillName = "code_template"),
        ExampleEntity(utterance = "ماذا يقول الملف المرفوع عن الميزانية؟", normalizedUtterance = "ماذا يقول الملف المرفوع عن الميزانيه", skillName = "file_qa"),
        ExampleEntity(utterance = "واش كاين في المستند على الأمان؟", normalizedUtterance = "ماذا يوجد في المستند علي الامان", skillName = "file_qa"),
        ExampleEntity(utterance = "Search my uploaded document for security rules", normalizedUtterance = "search my uploaded document for security rules", skillName = "file_qa"),
        ExampleEntity(utterance = "ابحث في ويكيبيديا عن الخوارزمي", normalizedUtterance = "ابحث في ويكيبيديا عن الخوارزمي", skillName = "web_fetch"),
        ExampleEntity(utterance = "جيبلي معلومات من الإنترنت عن قسنطينة", normalizedUtterance = "احضر معلومات من الانترنت عن قسنطينه", skillName = "web_fetch"),
        ExampleEntity(utterance = "Fetch Wikipedia summary for Constantine Algeria", normalizedUtterance = "fetch wikipedia summary for constantine algeria", skillName = "web_fetch"),
        ExampleEntity(utterance = "تعلم أن كلمة برك تعني فقط", normalizedUtterance = "تعلم ان كلمه برك تعني فقط", skillName = "feed_learn"),
        ExampleEntity(utterance = "تذكر أن مشروع ألفا يعتمد على Kotlin", normalizedUtterance = "تذكر ان مشروع الفا يعتمد علي kotlin", skillName = "feed_learn"),
        ExampleEntity(utterance = "Learn that when I say 'برك' it means 'فقط'", normalizedUtterance = "learn that when i say برك it means فقط", skillName = "feed_learn"),
        ExampleEntity(utterance = "جهز حزمة تطوير ميزة تصدير PDF", normalizedUtterance = "جهز حزمه تطوير ميزه تصدير pdf", skillName = "build_app_bundle"),
        ExampleEntity(utterance = "Build an app feature bundle for Habit Reminders", normalizedUtterance = "build an app feature bundle for habit reminders", skillName = "build_app_bundle")
    )

    val defaultKnowledge: List<KnowledgeEntity> = listOf(
        KnowledgeEntity(
            title = "معمارية NQ-Agent",
            content = "يعمل NQ-Agent على الفصل بين الفهم والاختيار (Intent Router) والتنفيذ البرمجي الصلب (Skill Runtime) مع حوكمة كاملة عبر قائمة الموافقة وسجل التدقيق والتراجع.",
            tags = "architecture,privacy,skills",
            source = "builtin"
        ),
        KnowledgeEntity(
            title = "إدارة الذاكرة والكاش",
            content = "يُحفظ كاش التطبيع العربي (500 مدخل) وفهارس BM25 للملفات في SQLite بهاش SHA-256، بينما لا تُخزّن إجابات الطلبات أبداً حفاظاً على الدقة.",
            tags = "ram,cache,bm25",
            source = "builtin"
        )
    )
}
