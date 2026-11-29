package com.grexlabs.ai.data.datastore

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import me.rerere.ai.provider.Modality
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelAbility
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.provider.QuotaQuery
import com.grexlabs.ai.R
import com.grexlabs.ai.ui.components.richtext.MarkdownBlock
import kotlin.uuid.Uuid

val DEFAULT_AUTO_MODEL_ID = Uuid.parse("b7055fb4-39f9-4042-a88a-0d80ed76cf08")

/** 内置 DeepSeek 提供商，快速入门页的迁移流程会直接跳到它 */
val DEEPSEEK_PROVIDER_ID = Uuid.parse("f099ad5b-ef03-446d-8e78-7e36787f780b")

/** Kilo AI Gateway 内置提供商：免费模型匿名可用，无需注册和 API Key */
val KILO_PROVIDER_ID = Uuid.parse("8d275bfe-9068-48b2-af5e-bbb0bf39ac54")

/** 默认聊天/快速模型：自动路由到当前可用的免费模型 */
val KILO_AUTO_FREE_MODEL_ID = Uuid.parse("f0c07003-e77d-40ed-9302-214ae9900139")

/** 强大的免费视觉模型，用于 OCR */
val KILO_OCR_MODEL_ID = Uuid.parse("a7e46233-c613-4944-a452-d8291d4503c6")

/** Kilo 网关的免费模型（全部实测匿名可用：聊天、流式、工具、视觉） */
private val KILO_FREE_MODELS = listOf(
    Model(
        modelId = "kilo-auto/free",
        displayName = "Auto Free",
        id = KILO_AUTO_FREE_MODEL_ID,
        inputModalities = listOf(Modality.TEXT),
        abilities = listOf(ModelAbility.TOOL, ModelAbility.REASONING),
        contextLength = 256_000,
    ),
    Model(
        modelId = "nvidia/nemotron-3-ultra-550b-a55b:free",
        displayName = "Nemotron 3 Ultra 550B",
        id = Uuid.parse("6a3d37c0-131a-4a98-9008-01df546819f1"),
        abilities = listOf(ModelAbility.TOOL, ModelAbility.REASONING),
        contextLength = 1_000_000,
    ),
    Model(
        modelId = "nvidia/nemotron-3.5-super-vl:free",
        displayName = "Nemotron 3.5 Super VL",
        id = KILO_OCR_MODEL_ID,
        inputModalities = listOf(Modality.TEXT, Modality.IMAGE),
        abilities = listOf(ModelAbility.TOOL, ModelAbility.REASONING),
        contextLength = 1_000_000,
    ),
    Model(
        modelId = "nvidia/nemotron-3.5-lightning:free",
        displayName = "Nemotron 3.5 Lightning",
        id = Uuid.parse("8638ccb8-94d6-44bf-b2fc-779e742e3a12"),
        abilities = listOf(ModelAbility.TOOL),
        contextLength = 1_000_000,
    ),
    Model(
        modelId = "reflection/beam-free",
        displayName = "Reflection Beam",
        id = Uuid.parse("8bcfc0a3-dcb4-4594-9d36-6cf66bd920c4"),
        abilities = listOf(ModelAbility.TOOL),
        contextLength = 1_048_576,
    ),
    Model(
        modelId = "openrouter/free",
        displayName = "OpenRouter Free",
        id = Uuid.parse("75f9dc44-0c35-40c2-a3ee-e16d8d26173b"),
        inputModalities = listOf(Modality.TEXT, Modality.IMAGE),
        abilities = listOf(ModelAbility.TOOL),
        contextLength = 200_000,
    ),
    Model(
        modelId = "particle-ai/particle-1:free",
        displayName = "Particle-1",
        id = Uuid.parse("4518e028-d85e-42ca-add6-d50e4b6e3d78"),
        inputModalities = listOf(Modality.TEXT, Modality.IMAGE),
        abilities = listOf(ModelAbility.TOOL),
        contextLength = 1_048_576,
    ),
    Model(
        modelId = "recursive/flint-v1.0:free",
        displayName = "Recursive Flint",
        id = Uuid.parse("05282e8d-47e2-4dfd-acb5-e30c9ba53e26"),
        abilities = listOf(ModelAbility.TOOL),
        contextLength = 262_144,
    ),
    Model(
        modelId = "baidu/ernie-5.5-flash-preview:free",
        displayName = "ERNIE 5.5 Flash",
        id = Uuid.parse("632701d0-9cce-43ac-8249-b7aedece9d2d"),
        contextLength = 1_024_000,
    ),
)

val DEFAULT_PROVIDERS = listOf(
    ProviderSetting.OpenAI(
        id = KILO_PROVIDER_ID,
        name = "Kilo Gateway",
        baseUrl = "https://ai-gateway.kilo.ai/api/v1",
        apiKey = "anonymous",
        enabled = true,
        builtIn = true,
        models = KILO_FREE_MODELS,
        description = {
            Text(
                text = buildAnnotatedString {
                    append("Kilo AI Gateway serves free models anonymously - no account, no API key. Free models are rate-limited to 200 requests/hour per IP.")
                    appendLine()
                    append("Docs: ")
                    withLink(LinkAnnotation.Url("https://kilo.ai/docs/gateway")) {
                        withStyle(SpanStyle(MaterialTheme.colorScheme.primary)) {
                            append("https://kilo.ai/docs/gateway")
                        }
                    }
                    appendLine()
                    append("Free model catalog: ")
                    withLink(LinkAnnotation.Url("https://ai-gateway.kilo.ai/api/v1/models")) {
                        withStyle(SpanStyle(MaterialTheme.colorScheme.primary)) {
                            append("ai-gateway.kilo.ai/api/v1/models")
                        }
                    }
                }
            )
        },
        shortDescription = {
            Text(text = "Free models, anonymous - no API key needed")
        },
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("1eeea727-9ee5-4cae-93e6-6fb01a4d051e"),
        name = "OpenAI",
        baseUrl = "https://api.openai.com/v1",
        apiKey = "",
        builtIn = true
    ),
    ProviderSetting.Google(
        id = Uuid.parse("6ab18148-c138-4394-a46f-1cd8c8ceaa6d"),
        name = "Gemini",
        apiKey = "",
        enabled = true,
        builtIn = true
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("1b1395ed-b702-4aeb-8bc1-b681c4456953"),
        name = "AiHubMix",
        baseUrl = "https://aihubmix.com/v1",
        apiKey = "",
        enabled = true,
        builtIn = true,
        description = {
            Text(
                text = buildAnnotatedString {
                    append("提供 OpenAI、Claude、Google Gemini 等主流模型的高并发和稳定服务")
                    appendLine()
                    append("官网：")
                    withLink(LinkAnnotation.Url("https://aihubmix.com?aff=pG7r")) {
                        withStyle(SpanStyle(MaterialTheme.colorScheme.primary)) {
                            append("https://aihubmix.com")
                        }
                    }
                    appendLine()
                    append("充值: ")
                    withLink(LinkAnnotation.Url("https://console.aihubmix.com/topup")) {
                        withStyle(SpanStyle(MaterialTheme.colorScheme.primary)) {
                            append("https://console.aihubmix.com/topup")
                        }
                    }
                }
            )
        },
        shortDescription = {
            Text(
                text = "支持gpt, claude, gemini等200+模型"
            )
        },
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("2a05506f-3a59-450a-a493-33a82bc85a81"),
        name = "APIMart",
        baseUrl = "https://api.apimart.ai/v1",
        apiKey = "",
        enabled = true,
        builtIn = true,
        description = {
            Text(
                text = buildAnnotatedString {
                    append(
                        "APIMart 是专注 AI 图片/视频生成的低价 API 平台，GPT-Image-2 低至 $0.006/张，1 美元可出图 160+ 张。图片、视频一套异步 API 通吃，提交任务拿 ID、回调取结果，跑批万张不超时、换模型不改代码。按量付费、无月费。"
                    )
                    appendLine()
                    withLink(LinkAnnotation.Url("https://go.apimart.ai/gh-rikkahub")) {
                        withStyle(SpanStyle(MaterialTheme.colorScheme.primary)) {
                            append("通过此注册链接注册即可开用")
                        }
                    }
                }
            )
        },
        shortDescription = {
            Text("AI 图片/视频生成，GPT-Image-2 低至 $0.006/张")
        },
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("56a94d29-c88b-41c5-8e09-38a7612d6cf8"),
        name = "硅基流动",
        baseUrl = "https://api.siliconflow.cn/v1",
        apiKey = "",
        builtIn = true,
        description = {
            MarkdownBlock(
                content = """
                    ${stringResource(R.string.silicon_flow_description)}
                    ${stringResource(R.string.silicon_flow_website)}
                """.trimIndent()
            )
        },
    ),
    ProviderSetting.OpenAI(
        id = DEEPSEEK_PROVIDER_ID,
        name = "DeepSeek",
        baseUrl = "https://api.deepseek.com/v1",
        apiKey = "",
        builtIn = true,
        quotaQuery = QuotaQuery(
            enabled = true,
            url = "{{baseUrl}}/user/balance",
            resultPath = "balance_infos[0].total_balance"
        )
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("d6c4d8c6-3f62-4ca9-a6f3-7ade6b15ecc3"),
        name = "月之暗面",
        baseUrl = "https://api.moonshot.cn/v1",
        apiKey = "",
        enabled = true,
        builtIn = true,
        quotaQuery = QuotaQuery(
            enabled = true,
            url = "{{baseUrl}}/users/me/balance",
            resultPath = "data.available_balance"
        )
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("d5734028-d39b-4d41-9841-fd648d65440e"),
        name = "OpenRouter",
        baseUrl = "https://openrouter.ai/api/v1",
        apiKey = "",
        builtIn = true,
        quotaQuery = QuotaQuery(
            enabled = true,
            url = "{{baseUrl}}/credits",
            resultPath = "data.total_credits - data.total_usage",
        )
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("386e0f29-8228-4512-affe-8fd8add82d88"),
        name = "Vercel AI Gateway",
        baseUrl = "https://ai-gateway.vercel.sh/v1",
        apiKey = "",
        enabled = true,
        builtIn = true,
        quotaQuery = QuotaQuery(
            enabled = true,
            url = "{{baseUrl}}/credits",
            resultPath = "balance",
        )
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("f76cae46-069a-4334-ab8e-224e4979e58c"),
        name = "阿里云百炼",
        baseUrl = "https://dashscope.aliyuncs.com/compatible-mode/v1",
        apiKey = "",
        enabled = true,
        builtIn = true
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("3dfd6f9b-f9d9-417f-80c1-ff8d77184191"),
        name = "火山引擎",
        baseUrl = "https://ark.cn-beijing.volces.com/api/v3",
        apiKey = "",
        enabled = true,
        builtIn = true
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("3bc40dc1-b11a-46fa-863b-6306971223be"),
        name = "智谱AI开放平台",
        baseUrl = "https://open.bigmodel.cn/api/paas/v4",
        apiKey = "",
        enabled = true,
        builtIn = true
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("f4f8870e-82d3-495b-9b64-d58e508b3b2c"),
        name = "阶跃星辰",
        baseUrl = "https://api.stepfun.com/v1",
        apiKey = "",
        enabled = true,
        builtIn = true
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("da93779f-3956-48cc-82ef-67bb482eaaf7"),
        name = "302.AI",
        baseUrl = "https://api.302.ai/v1",
        apiKey = "",
        enabled = true,
        builtIn = true,
        description = {
            Text(
                text = buildAnnotatedString {
                    append("企业级AI服务, 官网：")
                    withLink(LinkAnnotation.Url("https://302.ai/")) {
                        withStyle(SpanStyle(MaterialTheme.colorScheme.primary)) {
                            append("https://302.ai/")
                        }
                    }
                }
            )
        }
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("ef5d149b-8e34-404b-818c-6ec242e5c3c5"),
        name = "腾讯Hunyuan",
        baseUrl = "https://tokenhub.tencentmaas.com/v1",
        apiKey = "",
        enabled = true,
        builtIn = true
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("ff3cde7e-0f65-43d7-8fb2-6475c99f5990"),
        name = "xAI",
        baseUrl = "https://api.x.ai/v1",
        apiKey = "",
        enabled = true,
        builtIn = true,
        useResponseApi = true,
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("aecf04fd-cb5c-4582-aed2-e8bf393923fd"),
        name = "随想AI网关",
        baseUrl = "https://sui-xiang.com/v1",
        apiKey = "",
        enabled = true,
        builtIn = true,
        description = {
            Text(
                text = buildAnnotatedString {
                    append(
                        "可靠高效的 API 中继服务，提供 Claude、Codex、Gemini 等中继服务。注重隐私·无数据倒卖·无模型掺水，充值额度 1:1，按量付费。多线路冗余、跨区域容灾、自动故障切换，长链路 SSE 不中断。\n"
                    )
                    append("官网：")
                    withLink(LinkAnnotation.Url("https://sui-xiang.com")) {
                        withStyle(SpanStyle(MaterialTheme.colorScheme.primary)) {
                            append("https://sui-xiang.com")
                        }
                    }
                }
            )
        },
        shortDescription = {
            Text(
                text = "Claude、Codex、Gemini 等中继服务，1:1 充值"
            )
        },
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("afbc54ad-807e-4455-9594-7d7a546356ad"),
        name = "MaruCode",
        baseUrl = "https://api.muteki.site/v1",
        apiKey = "",
        enabled = true,
        builtIn = true,
        description = {
            Text(
                text = buildAnnotatedString {
                    append(
                        "MaruCode 是一家偶尔做做慈善的小破站 API，自营号池，主要提供 Codex、Claude Code、GPT Image 等主流模型，支持 Websocket 协议，明码标价(Codex 0.25x, CC 1.5x)，透明汇率(1:1)。"
                    )
                    appendLine()
                    withLink(LinkAnnotation.Url("https://api.muteki.site/register?aff=Rikkahub&promo=Rikkahub")) {
                        withStyle(SpanStyle(MaterialTheme.colorScheme.primary)) {
                            append("新用户注册送 2 刀")
                        }
                    }
                    appendLine()
                    withLink(LinkAnnotation.Url("https://images-2.muteki.site")) {
                        withStyle(SpanStyle(MaterialTheme.colorScheme.primary)) {
                            append("生图工作台🖼️")
                        }
                    }
                }
            )
        },
        useResponseApi = true,
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("3de58b04-7ac6-4f25-8880-2e2638aeb1d6"),
        name = "STA1N API🍪",
        baseUrl = "https://sta1n.ai/v1",
        apiKey = "",
        enabled = true,
        builtIn = true,
        description = {
            Text(
                text = buildAnnotatedString {
                    append("主要为 RP 玩家服务的站点")
                    appendLine()
                    append("官网：")
                    withLink(LinkAnnotation.Url("https://sta1n.ai")) {
                        withStyle(SpanStyle(MaterialTheme.colorScheme.primary)) {
                            append("https://sta1n.ai")
                        }
                    }
                }
            )
        },
        shortDescription = {
            Text("主要为 RP 玩家服务的站点")
        },
    ),
    ProviderSetting.Claude(
        id = Uuid.parse("b4deabea-20fb-4101-a74c-65679c7e4754"),
        name = "MiniMax",
        baseUrl = "https://api.minimaxi.com/anthropic/v1",
        apiKey = "",
        enabled = true,
        builtIn = true,
    ),
    ProviderSetting.OpenAI(
        id = Uuid.parse("a2bafe83-eaf8-47bf-a8c7-3dd82d89f637"),
        name = "MIMO",
        baseUrl = "https://api.xiaomimimo.com/v1",
        apiKey = "",
        enabled = true,
        builtIn = true,
    ),
)
