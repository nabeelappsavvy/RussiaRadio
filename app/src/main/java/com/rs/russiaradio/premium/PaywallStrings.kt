package com.rs.russiaradio.premium

import java.util.Locale

/**
 * Paywall string table — DEVICE-LANGUAGE RULE (Nabeel's standing order,
 * 2026-11-29): the paywall follows the PHONE'S language. Translations
 * ship for English + Russian (the market language); the selection is
 * device locale first, then the market language (Russian), then
 * English. Every paywall-visible string — CTA, plan rows, disclosure,
 * trust row, restore, and the offer/error strings built in
 * [PremiumManager] — resolves through here, so no hard-coded language
 * can bleed into the paywall again (the Poland-template Polish bleed
 * was QA defect D1, fixed 2026-11-30).
 */
class PaywallStrings(
    val closeDesc: String,
    val heroSubtitle: String,
    val benefit1Title: String,
    val benefit1Sub: String,
    val benefit2Title: String,
    val benefit2Sub: String,
    val benefit3Title: String,
    val benefit3Sub: String,
    val benefit4Title: String,
    val benefit4Sub: String,
    val planAnnual: String,
    val planMonthly: String,
    val billedMonthly: String,
    val billedAnnualPlain: String,
    val headlinePlain: String,
    val renewalNoPrice: String,
    val securePayment: String,
    val cancelAnytime: String,
    val restoreLine: String,
    val buttonTrial: String,
    val buttonPlain: String,
    val periodMonth: String,
    val periodYear: String,
    val annualBadge: String,
    val notReadyMsg: String,
    val notConfiguredMsg: String,
    val noPurchaseFoundMsg: String,
    private val billedAnnualFmt: String,
    private val disclosureTrialFmt: String,
    private val disclosurePlainFmt: String,
    private val headlineTrialFmt: String,
    private val headlineSubscribeFmt: String,
    private val perMonthFmt: String,
    private val trialFmt: String,
    private val badgeComputedFmt: String,
    private val unitDayOne: String,
    private val unitDayMany: String,
    private val unitWeekOne: String,
    private val unitWeekMany: String,
    private val unitMonthOne: String,
    private val unitMonthMany: String,
    private val unitYearOne: String,
    private val unitYearMany: String
) {
    fun billedAnnual(priceText: String): String = billedAnnualFmt.format(priceText)
    fun disclosureTrial(trialText: String, priceWithPeriod: String): String =
        disclosureTrialFmt.format(trialText, priceWithPeriod)
    fun disclosurePlain(priceWithPeriod: String): String = disclosurePlainFmt.format(priceWithPeriod)
    fun headlineTrial(trialText: String, priceWithPeriod: String): String =
        headlineTrialFmt.format(trialText, priceWithPeriod)
    fun headlineSubscribe(priceWithPeriod: String): String = headlineSubscribeFmt.format(priceWithPeriod)
    fun perMonth(symbol: String, amount: Double): String = perMonthFmt.format(symbol, amount)
    fun trial(value: Int, unit: TrialUnit): String {
        val word = when (unit) {
            TrialUnit.DAY -> if (value == 1) unitDayOne else unitDayMany
            TrialUnit.WEEK -> if (value == 1) unitWeekOne else unitWeekMany
            TrialUnit.MONTH -> if (value == 1) unitMonthOne else unitMonthMany
            TrialUnit.YEAR -> if (value == 1) unitYearOne else unitYearMany
        }
        return trialFmt.format(value, word)
    }
    fun badgeComputed(pct: Long): String = badgeComputedFmt.format(pct)

    enum class TrialUnit { DAY, WEEK, MONTH, YEAR }

    companion object {
        private val RUSSIAN = PaywallStrings(
            closeDesc = "Закрыть",
            heroSubtitle = "Ваше радио — без перерывов.",
            benefit1Title = "Без рекламы",
            benefit1Sub = "Никакая реклама не прервёт песню на середине — программа ваша от начала до конца.",
            benefit2Title = "Лучшее качество — первым",
            benefit2Sub = "Если у станции несколько потоков, Premium выбирает самый чистый.",
            benefit3Title = "Добавьте свою станцию",
            benefit3Sub = "Есть поток, которого нет в списке? Вставьте ссылку — и он появится среди ваших станций.",
            benefit4Title = "Засыпайте под радио",
            benefit4Sub = "Установите таймер сна — и мы всё сделаем сами: звук будет затихать постепенно и не потревожит ваш сон.",
            planAnnual = "Годовая",
            planMonthly = "Ежемесячная",
            billedMonthly = "Гибко — продлевается каждый месяц",
            billedAnnualPlain = "Списывается раз в год",
            headlinePlain = "Подписаться",
            renewalNoPrice = "Продлевается автоматически. Отменить можно в любое время в Google Play.",
            securePayment = "Безопасная оплата через Google Play",
            cancelAnytime = "Отмена в любое время",
            restoreLine = "Уже есть подписка? Восстановить покупку",
            buttonTrial = "ПОПРОБОВАТЬ БЕСПЛАТНО И ПОДПИСАТЬСЯ",
            buttonPlain = "ПОДПИСАТЬСЯ",
            periodMonth = "/месяц",
            periodYear = "/год",
            annualBadge = "Выгоднее всего — экономия 44%",
            notReadyMsg = "Подписки ещё не готовы. Попробуйте позже.",
            notConfiguredMsg = "Подписки ещё не настроены — они появятся в полной версии.",
            noPurchaseFoundMsg = "Предыдущих покупок не найдено.",
            billedAnnualFmt = "Списывается %s в год",
            disclosureTrialFmt = "%s, затем %s. Продлевается автоматически — отмена в любое время.",
            disclosurePlainFmt = "%s, продлевается автоматически. Отменить можно в любое время в Google Play.",
            headlineTrialFmt = "%s, затем %s",
            headlineSubscribeFmt = "Подписаться — %s",
            perMonthFmt = "%s%.2f/месяц",
            trialFmt = "Бесплатно %d %s",
            badgeComputedFmt = "Выгоднее всего — экономия %d%%",
            unitDayOne = "день", unitDayMany = "дней",
            unitWeekOne = "неделя", unitWeekMany = "недель",
            unitMonthOne = "месяц", unitMonthMany = "месяцев",
            unitYearOne = "год", unitYearMany = "лет"
        )

        private val ENGLISH = PaywallStrings(
            closeDesc = "Close",
            heroSubtitle = "Your radio, uninterrupted.",
            benefit1Title = "No ads",
            benefit1Sub = "No ad cutting into the middle of a song — the programme is yours from start to finish.",
            benefit2Title = "Best quality first",
            benefit2Sub = "When a station has more than one stream, Premium picks the cleanest one.",
            benefit3Title = "Add Your Own Station",
            benefit3Sub = "Have a stream that isn't on the list? Paste the link and it joins your stations.",
            benefit4Title = "Sleep with the radio on",
            benefit4Sub = "Set the sleep timer and we'll handle the rest — the sound fades gently and never disturbs your sleep.",
            planAnnual = "Annual",
            planMonthly = "Monthly",
            billedMonthly = "Flexible — renews every month",
            billedAnnualPlain = "Billed yearly",
            headlinePlain = "Subscribe",
            renewalNoPrice = "Renews automatically. Cancel anytime in Google Play.",
            securePayment = "Secure payment via Google Play",
            cancelAnytime = "Cancel anytime",
            restoreLine = "Already subscribed? Restore your purchase",
            buttonTrial = "TRY IT FREE & SUBSCRIBE",
            buttonPlain = "SUBSCRIBE",
            periodMonth = "/month",
            periodYear = "/year",
            annualBadge = "Best value — save 44%",
            notReadyMsg = "Subscriptions aren't ready yet. Please try again later.",
            notConfiguredMsg = "Subscriptions aren't configured yet — they arrive with the full version.",
            noPurchaseFoundMsg = "No previous purchase found.",
            billedAnnualFmt = "Billed %s per year",
            disclosureTrialFmt = "%s, then %s. Automatically renews — cancel anytime.",
            disclosurePlainFmt = "%s, automatically renews. Cancel anytime in Google Play.",
            headlineTrialFmt = "%s, then %s",
            headlineSubscribeFmt = "Subscribe — %s",
            perMonthFmt = "%s%.2f/month",
            trialFmt = "Free for %d %s",
            badgeComputedFmt = "Best value — save %d%%",
            unitDayOne = "day", unitDayMany = "days",
            unitWeekOne = "week", unitWeekMany = "weeks",
            unitMonthOne = "month", unitMonthMany = "months",
            unitYearOne = "year", unitYearMany = "years"
        )

        /**
         * The string set for the phone's current language: device locale
         * first (Russian for ru, English for en); any other device
         * language has no translation yet, so it falls back to the
         * market language (Russian) per the device-language rule.
         * Resolved on every call so a device-locale change is honoured
         * the next time the paywall is composed.
         */
        fun current(): PaywallStrings = when (Locale.getDefault().language) {
            "en" -> ENGLISH
            "ru" -> RUSSIAN
            else -> RUSSIAN
        }
    }
}
