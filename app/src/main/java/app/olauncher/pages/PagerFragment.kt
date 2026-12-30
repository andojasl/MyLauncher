package app.olauncher.pages

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.core.util.Consumer
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import app.olauncher.data.Prefs
import app.olauncher.databinding.FragmentPagerBinding
import app.olauncher.helper.isEinkDisplay
import app.olauncher.helper.isSystemAnimationsDisabled
import app.olauncher.ui.BaseFragment

class PagerFragment : BaseFragment() {

    private var _binding: FragmentPagerBinding? = null
    private val binding get() = _binding!!

    private var pages: List<Page> = emptyList()
    private lateinit var backCallback: OnBackPressedCallback

    // The Home button re-delivers the launcher intent to this singleTask activity.
    private val newIntentListener = Consumer<Intent> { showPage(Page.DEFAULT, smooth = false) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentPagerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        pages = Page.visible(PageSettings(Prefs(requireContext()).widgetsPageEnabled))
        binding.pager.adapter = PagesAdapter(childFragmentManager, viewLifecycleOwner.lifecycle, pages)
        binding.pager.offscreenPageLimit = 1
        (binding.pager.getChildAt(0) as? RecyclerView)?.overScrollMode = View.OVER_SCROLL_NEVER
        binding.pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) = applyPageState(position)
        })

        backCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() {
                showPage(Page.DEFAULT)
            }
        }
        requireActivity().addOnNewIntentListener(newIntentListener)
    }

    // MainActivity's always enabled back callback is bound to the activity lifecycle and re-added on
    // every ON_START, which runs after fragment views start. Adding ours on resume keeps it on top.
    override fun onResume() {
        super.onResume()
        requireActivity().onBackPressedDispatcher.addCallback(backCallback)
    }

    override fun onPause() {
        backCallback.remove()
        super.onPause()
    }

    // ViewPager2 applies its restored item during restoreHierarchyState, after onViewCreated,
    // so Home is forced here to win over it.
    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        binding.pager.setCurrentItem(pages.indexOf(Page.DEFAULT), false)
        applyPageState(binding.pager.currentItem)
    }

    fun showPage(page: Page, smooth: Boolean = true): Boolean {
        val pager = _binding?.pager ?: return false
        val index = pages.indexOf(page)
        if (index < 0) return false
        val ctx = requireContext()
        pager.setCurrentItem(index, smooth && !ctx.isSystemAnimationsDisabled() && !ctx.isEinkDisplay())
        return true
    }

    // Home keeps every touch for its own gesture listeners; the pager only drags on other pages.
    private fun applyPageState(position: Int) {
        val page = pages.getOrNull(position) ?: return
        binding.pager.isUserInputEnabled = page != Page.HOME
        backCallback.isEnabled = page != Page.DEFAULT
    }

    override fun onDestroyView() {
        requireActivity().removeOnNewIntentListener(newIntentListener)
        super.onDestroyView()
        _binding = null
    }
}
