package app.freesail.tv.ui

import android.app.Application
import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.MutableCreationExtras

/**
 * The back stack of screens beyond the top-level tabs, and the view models
 * that belong to them. Kept in an activity-scoped view model, so the stack
 * and its view models survive a configuration change together and are
 * released together when the activity finishes.
 *
 * App pages get their own [ViewModelStore], cleared the moment the page
 * leaves the stack (Back, a tab, Post or Settings), so a visited page no
 * longer keeps its view model and coroutines for the life of the activity.
 * Other screens keep the activity's view models, as before.
 *
 * Every change to the stack goes through [push], [pop] and [clear].
 */
class RouteStack<R : Any>(private val ownsStore: (R) -> Boolean) : ViewModel() {
    class Entry<R>(val key: Long, val route: R)

    private var nextKey = 0L
    private val stores = HashMap<Long, ViewModelStore>()
    private val retiredStores = HashMap<Long, ViewModelStore>()
    val entries = mutableStateListOf<Entry<R>>()

    val top: Entry<R>? get() = entries.lastOrNull()
    val isEmpty: Boolean get() = entries.isEmpty()

    fun push(route: R) {
        val entry = Entry(nextKey++, route)
        if (ownsStore(route)) stores[entry.key] = ViewModelStore()
        entries.add(entry)
    }

    fun pop() {
        if (entries.isEmpty()) return
        release(entries.removeAt(entries.lastIndex))
    }

    /** Removes the top entry but keeps its ViewModelStore alive until [flushRetired] runs after exit animations. */
    fun popDeferred() {
        if (entries.isEmpty()) return
        val entry = entries.removeAt(entries.lastIndex)
        stores.remove(entry.key)?.let { retiredStores[entry.key] = it }
    }

    fun clear() {
        while (entries.isNotEmpty()) pop()
    }

    /** Removes all entries while deferring store release until [flushRetired] runs after exit animations. */
    fun clearDeferred() {
        while (entries.isNotEmpty()) popDeferred()
    }

    /** Clears retired stores that are no longer rendered by any active or exiting transition. */
    fun flushRetired(keepKeys: Set<Long> = emptySet()) {
        val iter = retiredStores.entries.iterator()
        while (iter.hasNext()) {
            val (k, store) = iter.next()
            if (k !in keepKeys) {
                store.clear()
                iter.remove()
            }
        }
    }

    /** The store for [entry]'s own view models (including exiting entries pending release), or null if it uses the activity's. */
    fun storeOf(entry: Entry<R>): ViewModelStore? = stores[entry.key] ?: retiredStores[entry.key]

    /** How many per-page stores are alive (for tests). */
    internal val liveStores: Int get() = stores.size

    private fun release(entry: Entry<R>) {
        stores.remove(entry.key)?.clear()
    }

    override fun onCleared() {
        entries.clear()
        stores.values.forEach { it.clear() }
        stores.clear()
        retiredStores.values.forEach { it.clear() }
        retiredStores.clear()
    }
}

/** Lets `viewModel()` inside an app page use that page's own store (with the factory AndroidViewModels need). */
class RouteViewModelOwner(
    override val viewModelStore: ViewModelStore,
    private val application: Application,
) : ViewModelStoreOwner, HasDefaultViewModelProviderFactory {
    override val defaultViewModelProviderFactory: ViewModelProvider.Factory
        get() = ViewModelProvider.AndroidViewModelFactory.getInstance(application)
    override val defaultViewModelCreationExtras: CreationExtras
        get() = MutableCreationExtras().apply { set(ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY, application) }
}
