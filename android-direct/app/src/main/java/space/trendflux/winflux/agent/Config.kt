package space.trendflux.winflux.agent

// Where the app talks to. The key is the public one every WinFlux browser already receives; it
// grants nothing by itself. All access comes from the signed-in person's own session.
object Config {
    const val APP_URL = "https://trendflux.space"
    const val DATA_URL = "https://mrenouavnsftksxoljvq.supabase.co"
    const val PUBLIC_KEY = "sb_publishable_ofiVqAgJQBokFsdEMmvkBg_lFEL0U5y"
}
