package com.churchservants.popebooks

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.database.sqlite.SQLiteDatabase
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.churchservants.popebooks.ui.theme.PopebooksTheme
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DailyQuoteHeaderCard(
    quote: Quote = remember { QuoteRepository.getQuoteForToday() },
    onQuoteClick: ((bookId: Int, pageNumber: Int) -> Unit)? = null
) {
    val context = LocalContext.current
    val quoteCopiedMsg = stringResource(R.string.quote_copied)

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .then(
                if (onQuoteClick != null) {
                    Modifier.clickable { onQuoteClick(quote.bookId, quote.pageNumber) }
                } else Modifier
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.FormatQuote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.quote_of_the_day),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("Pope Quote", "${quote.text}\n— ${quote.bookName}")
                        clipboard.setPrimaryClip(clip)
                        Toast.makeText(context, quoteCopiedMsg, Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = stringResource(R.string.copy_quote),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = {
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, "${quote.text}\n\n— ${quote.bookName} (تطبيق كتب البابا شنودة)")
                            type = "text/plain"
                        }
                        val shareIntent = Intent.createChooser(sendIntent, null)
                        context.startActivity(shareIntent)
                    },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = stringResource(R.string.share_quote),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "“${quote.text}”",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "— ${quote.bookName} (${stringResource(R.string.book_page_no, "", quote.pageNumber.toString()).trim()})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.align(Alignment.End)
            )
        }
    }
}

@Composable
fun BookListPanel(
    db: SQLiteDatabase,
    currentBookId: Int = -1,
    onBookSelected: (Int) -> Unit,
    onNavigateToReader: ((bookId: Int, pageNumber: Int) -> Unit)? = null
) {
    val books by produceState<List<Book>>(initialValue = emptyList()) {
        value = withContext(Dispatchers.IO) {
            loadBooks(db)
        }
    }
    val scrollState = rememberLazyListState()

    LaunchedEffect(currentBookId) {
        if (currentBookId != -1 && books.isNotEmpty()) {
            val index = books.indexOfFirst { it.id == currentBookId }
            if (index != -1 && !scrollState.isScrollInProgress) {
                val lazyColumnIndex = index + 1
                scrollState.scrollToItem((lazyColumnIndex - 2).coerceAtLeast(0))
            }
        }
    }

    LazyColumn(
        state = scrollState,
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            DailyQuoteHeaderCard(
                onQuoteClick = { bookId, pageNumber ->
                    if (onNavigateToReader != null) {
                        onNavigateToReader(bookId, pageNumber)
                    } else {
                        onBookSelected(bookId)
                    }
                }
            )
        }
        items(books) { book ->
            BookItem(book, isSelected = book.id == currentBookId) {
                onBookSelected(book.id)
            }
            HorizontalDivider()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookListScreen(
    navController: NavController,
    db: SQLiteDatabase,
    sharedPreferences: SharedPreferences
) {
    val context = LocalContext.current
    val stoppedAtBook by remember {
        mutableIntStateOf(
            sharedPreferences.getInt(
                "stopped_at_book",
                1
            ) ?: 1
        )
    }

    var rewardedAd by remember { mutableStateOf<RewardedAd?>(null) }
    var showDailyQuoteDialog by remember { mutableStateOf(false) }

    if (showDailyQuoteDialog) {
        DailyQuoteDialog(
            onDismiss = { showDailyQuoteDialog = false },
            onNavigateToReader = { bookId, pageNumber ->
                navController.navigate("bookReader/$bookId/$pageNumber")
            }
        )
    }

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

    PopebooksTheme {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        AppTitle(stringResource(R.string.titleIn))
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
                            navController.navigate("searchScreen")
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = "search in all books",
                            )
                        }
                        IconButton(onClick = {
                            navController.navigate("aboutScreen")
                        }) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = "about app",
                            )
                        }
                        IconButton(onClick = {
                            showDailyQuoteDialog = true
                        }) {
                            Icon(
                                imageVector = Icons.Filled.FormatQuote,
                                contentDescription = stringResource(R.string.daily_quote),
                            )
                        }
                    },
                )
            },
            floatingActionButton = {
                rewardedAd?.let { ad ->
                    FloatingActionButton(onClick = {
                        ad.show(context as android.app.Activity) {
                            // User earned reward
                            rewardedAd = null // Reset for next time if needed, or just leave it
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = "Watch Reward Ad"
                        )
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        ) { innerPadding ->
            Column(modifier = Modifier.padding(innerPadding)) {
                BannerAdView(adUnitId = "ca-app-pub-4971969455307153/9009932763")
                BookListPanel(
                    db = db,
                    currentBookId = stoppedAtBook,
                    onBookSelected = { bookId ->
                        navController.navigate("bookReader/$bookId/1")
                    },
                    onNavigateToReader = { bookId, pageNumber ->
                        navController.navigate("bookReader/$bookId/$pageNumber")
                    }
                )
            }
        }
    }
}

@Composable
fun BookItem(book: Book, isSelected: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else Color.Transparent)
            .clickable { onClick() }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            book.name,
            fontSize = 18.sp,
            fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f), // to have the full width, so it can be RTL by the content direction
            style = TextStyle(textDirection = TextDirection.Content),
        )
    }
}
