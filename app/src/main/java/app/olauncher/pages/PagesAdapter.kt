package app.olauncher.pages

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.viewpager2.adapter.FragmentStateAdapter

class PagesAdapter(
    fragmentManager: FragmentManager,
    lifecycle: Lifecycle,
    val pages: List<Page>,
) : FragmentStateAdapter(fragmentManager, lifecycle) {

    override fun getItemCount(): Int = pages.size

    override fun createFragment(position: Int): Fragment = pages[position].newFragment()

    // Stable ids let a restored fragment be discarded when its page is no longer shown.
    override fun getItemId(position: Int): Long = pages[position].itemId

    override fun containsItem(itemId: Long): Boolean = pages.any { it.itemId == itemId }
}
