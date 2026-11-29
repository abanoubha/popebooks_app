package com.churchservants.popebooks

import android.content.Context
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.navigation.NavController
import com.churchservants.popebooks.ui.theme.PopebooksTheme
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderPanel(
    bookId: Int,
    db: SQLiteDatabase,
    modifier: Modifier = Modifier,
    initialPage: Int = 1,
    currentPage: Int = 1,
    scrollState: LazyListState = rememberLazyListState(),
    sharedPreferences: SharedPreferences? = null,
    onShowSnackbar: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val prefs = sharedPreferences ?: remember(context) {
        context.getSharedPreferences("user_prefs", Context.MODE_PRIVATE)
    }

    var maxPages by remember(bookId) { mutableIntStateOf(0) }
    var bookName by remember(bookId) { mutableStateOf("") }
    var showBottomSheet by remember { mutableStateOf(false) }

    var bookmarkedPages by remember(bookId, prefs) {
        mutableStateOf(loadBookmarks(prefs).filter { it.bookId == bookId }.map { it.pageNumber }.toSet())
    }

    DisposableEffect(prefs, bookId) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            if (key == "bookmarks_json" && p != null) {
                bookmarkedPages = loadBookmarks(p).filter { it.bookId == bookId }.map { it.pageNumber }.toSet()
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
        }
    }

    LaunchedEffect(bookId) {
        maxPages = withContext(Dispatchers.IO) {
            getMaxPageCount(db, bookId)
        }
        bookName = withContext(Dispatchers.IO) {
            getBookName(db, bookId)
        }
    }

    LaunchedEffect(bookId, currentPage, maxPages) {
        if (currentPage > 0 && currentPage <= maxPages) {
            scrollState.scrollToItem(currentPage - 1)
        }
    }

    val bookmarkAddedMsg = stringResource(R.string.bookmark_added)
    val bookmarkRemovedMsg = stringResource(R.string.bookmark_removed)
    val scope = rememberCoroutineScope()

    val firstVisibleItem by remember {
        derivedStateOf { scrollState.firstVisibleItemIndex + 1 }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = scrollState,
            modifier = Modifier.fillMaxSize()
        ) {
            items(maxPages) { index ->
                val pageNumber = index + 1
                val pageContent by produceState<String?>(initialValue = null, bookId, pageNumber) {
                    value = withContext(Dispatchers.IO) {
                        loadPageContent(db, bookId, pageNumber)
                    }
                }
                val isPageBookmarked = bookmarkedPages.contains(pageNumber)

                Column {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 4.dp)
                    ) {
                        IconButton(
                            onClick = {
                                val snippet = pageContent?.take(100) ?: ""
                                val isAdded = toggleBookmark(
                                    prefs,
                                    Bookmark(bookId, bookName, pageNumber, snippet)
                                )
                                val msg = if (isAdded) bookmarkAddedMsg else bookmarkRemovedMsg
                                onShowSnackbar?.invoke(msg)
                            },
                            modifier = Modifier.align(AbsoluteAlignment.TopRight)
                        ) {
                            Icon(
                                imageVector = if (isPageBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                contentDescription = if (isPageBookmarked) stringResource(R.string.delete_bookmark) else stringResource(R.string.add_bookmark),
                                tint = if (isPageBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (pageContent != null) {
                        Text(
                            text = pageContent!!,
                            fontSize = 20.sp,
                            textAlign = TextAlign.Right,
                            style = TextStyle(textDirection = TextDirection.Content),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .wrapContentWidth(Alignment.CenterHorizontally)
                        )
                    }
                    HorizontalDivider()
                }
            }
        }

        // Floating Note
        val isCurrentPageBookmarked = bookmarkedPages.contains(firstVisibleItem)

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 8.dp,
            tonalElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 16.dp, start = 16.dp, end = 16.dp)
                .clickable {
                    showBottomSheet = true
                }
        ) {
            Row(
                modifier = Modifier
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.book_page_no, bookName, "$firstVisibleItem / $maxPages"),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = {
                        val isAdded = toggleBookmark(
                            prefs,
                            Bookmark(bookId, bookName, firstVisibleItem, "")
                        )
                        val msg = if (isAdded) bookmarkAddedMsg else bookmarkRemovedMsg
                        onShowSnackbar?.invoke(msg)
                    }
                ) {
                    Icon(
                        imageVector = if (isCurrentPageBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = if (isCurrentPageBookmarked) stringResource(R.string.delete_bookmark) else stringResource(R.string.add_bookmark),
                        tint = if (isCurrentPageBookmarked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Bottom Sheet showing all pages / titles / bookmark icons
        if (showBottomSheet) {
            ModalBottomSheet(
                onDismissRequest = { showBottomSheet = false }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                ) {
                    Text(
                        text = bookName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .align(Alignment.CenterHorizontally)
                    )
                    HorizontalDivider()
                    PageListPanel(
                        bookId = bookId,
                        db = db,
                        currentPage = firstVisibleItem,
                        sharedPreferences = prefs,
                        onPageSelected = { pageNumber ->
                            scope.launch {
                                scrollState.scrollToItem(pageNumber - 1)
                            }
                            showBottomSheet = false
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookReaderScreen(
    bookId: Int,
    pageNumber: Int,
    db: SQLiteDatabase,
    navController: NavController,
    sharedPreferences: SharedPreferences
) {
    var currentPage by remember { mutableIntStateOf(pageNumber) }
    var maxPages by remember { mutableIntStateOf(0) }
    var bookName by remember { mutableStateOf("") }

    var fontScale by remember {
        mutableFloatStateOf(sharedPreferences.getFloat("font_scale", 1.0f))
    }

    val context = LocalContext.current
    var rewardedAd by remember { mutableStateOf<RewardedAd?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        RewardedAd.load(
            context,
            "ca-app-pub-4971969455307153/2790390808",
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdFailedToLoad(adError: LoadAdError) {
                    rewardedAd = null
                }

                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                }
            }
        )
    }

    LaunchedEffect(bookId) {
        maxPages = getMaxPageCount(db, bookId)
        bookName = getBookName(db, bookId)
    }

    LaunchedEffect(bookId, currentPage) {
        sharedPreferences.edit { putInt("stopped_at_book", bookId) }
        sharedPreferences.edit { putInt("stopped_at_page", currentPage) }
    }

    LaunchedEffect(fontScale) {
        sharedPreferences.edit { putFloat("font_scale", fontScale) }
    }

    BackHandler {
        navController.popBackStack()
    }

    PopebooksTheme(fontScale = fontScale) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { AppTitle(bookName) },
                    navigationIcon = {
                        IconButton(onClick = {
                            navController.popBackStack()
                        }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            navController.navigate("bookmarksScreen")
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Bookmarks,
                                contentDescription = stringResource(R.string.bookmarks),
                            )
                        }
                        IconButton(onClick = {
                            fontScale = (fontScale + 0.1f).coerceAtMost(4.0f)
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Increase font size",
                            )
                        }
                        IconButton(onClick = {
                            fontScale = (fontScale - 0.1f).coerceAtLeast(1.0f)
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Remove,
                                contentDescription = "Decrease font size",
                            )
                        }
                        IconButton(onClick = {
                            navController.navigate("searchBookScreen/$bookId")
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "search in the book's content",
                            )
                        }
                    },
                )
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                rewardedAd?.let { ad ->
                    FloatingActionButton(
                        onClick = {
                            ad.show(context as android.app.Activity) {
                                // User earned reward
                                rewardedAd = null
                            }
                        },
                        modifier = Modifier.padding(bottom = 60.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = "Watch Reward Ad"
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        ) { innerPadding ->
            ReaderPanel(
                bookId = bookId,
                db = db,
                currentPage = pageNumber,
                sharedPreferences = sharedPreferences,
                onShowSnackbar = { msg ->
                    scope.launch {
                        snackbarHostState.showSnackbar(msg)
                    }
                },
                modifier = Modifier.padding(innerPadding)
            )
        }
    }
}

