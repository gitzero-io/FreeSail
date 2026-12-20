package app.freesail.tv.util

/** What Back does when no screen has a use for it first (Search's keyboard and query, dialogs, viewers). */
enum class BackAction {
    /** Leave the page opened on top of the tabs (an app, Post, Settings, the setup guide). */
    ClosePage,
    /** From the screen's content to its tab in the top bar. Search is a tab too. */
    FocusTab,
    /** From another tab's place in the top bar (Search's too) to Home. */
    GoHome,
    /** Nothing left to go back to: Android leaves the app. */
    LeaveApp,
}

fun backAction(pageOpen: Boolean, topBarFocused: Boolean, onHome: Boolean): BackAction = when {
    pageOpen -> BackAction.ClosePage
    !topBarFocused -> BackAction.FocusTab
    !onHome -> BackAction.GoHome
    else -> BackAction.LeaveApp
}
