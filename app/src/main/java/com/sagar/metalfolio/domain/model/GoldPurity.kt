package com.sagar.metalfolio.domain.model

/** Gold purity grades tracked in v1. Applies to GOLD only. */
enum class GoldPurity(val displayName: String) {
    K24("24K"),
    K22("22K"),
    K18("18K"),
}
