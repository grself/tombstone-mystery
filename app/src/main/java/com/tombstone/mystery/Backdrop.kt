package com.tombstone.mystery

enum class Backdrop(
    val displayName: String,
    val era: String,
    val tagline: String
) {
    NEWSPAPER_WAR(
        "Epitaph vs. Nugget",
        "1881–1882",
        "Political intrigue and rival factions"
    ),
    MINERS_STRIKE(
        "The Miners' Strike",
        "1884",
        "Labor tension and class conflict"
    ),
    HEATH_LYNCHING(
        "Aftermath of the Lynch Mob",
        "February 1884",
        "Vigilante justice and its dark aftermath"
    ),
    SILVER_COLLAPSE(
        "The Silver Collapse",
        "1885–1886",
        "Economic despair and desperate men"
    )
}
