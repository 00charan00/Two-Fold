package com.twofold.app.navigation

/** What tapping a bottom tab does. */
enum class TabAction {
    /** A tab that is not selected: open its default (start) view, whatever was open there before. */
    OPEN_DEFAULT,

    /** Home, already selected and at the top of its start view: scroll up to the top. */
    SCROLL_HOME_TO_TOP,

    /** The selected tab while a screen inside it is open: go back to the tab's start view. */
    POP_TO_START,

    /** Health or More, already selected at its start view: show it fresh (default section, scrolled to the top). */
    RESET_SCREEN,

    /** Planner or Explore, already on their start page: nothing to do. */
    NOTHING,
}

/** The rule for the bottom tabs (the user's navigation request), kept free of Android so it can be unit tested. */
object TabNavigation {
    /**
     * @param tab the tab that was tapped
     * @param isSelected whether that tab owns the screen that is open now
     * @param atStartView whether the open screen is that tab's start view
     */
    fun actionFor(tab: TopLevelDestination, isSelected: Boolean, atStartView: Boolean): TabAction = when {
        !isSelected -> TabAction.OPEN_DEFAULT
        !atStartView -> TabAction.POP_TO_START
        tab == TopLevelDestination.Home -> TabAction.SCROLL_HOME_TO_TOP
        tab == TopLevelDestination.Health || tab == TopLevelDestination.More -> TabAction.RESET_SCREEN
        else -> TabAction.NOTHING
    }
}
