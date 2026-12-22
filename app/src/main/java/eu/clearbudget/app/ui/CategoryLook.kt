package eu.clearbudget.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Autorenew
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.DirectionsBus
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.ShoppingBasket
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Umbrella
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import eu.clearbudget.app.R
import eu.clearbudget.app.data.Category

private class ColorLook(val color: Color, @param:StringRes val label: Int)

private class SymbolLook(val icon: ImageVector, @param:StringRes val label: Int)

/** Every colour has at least 3.4:1 contrast to white and to the pages and cards in light and dark. */
private val colors = linkedMapOf(
    "green" to ColorLook(Color(0xFF2F8E4F), R.string.color_green),
    "orange" to ColorLook(Color(0xFFC6601C), R.string.color_orange),
    "blue" to ColorLook(Color(0xFF3380CC), R.string.color_blue),
    "teal" to ColorLook(Color(0xFF258992), R.string.color_teal),
    "violet" to ColorLook(Color(0xFF916AC7), R.string.color_violet),
    "pink" to ColorLook(Color(0xFFCC4E97), R.string.color_pink),
    "red" to ColorLook(Color(0xFFD3524E), R.string.color_red),
    "indigo" to ColorLook(Color(0xFF6977CD), R.string.color_indigo),
    "ochre" to ColorLook(Color(0xFF9E771C), R.string.color_ochre),
    "grey" to ColorLook(Color(0xFF6C8090), R.string.color_grey),
    "olive" to ColorLook(Color(0xFF6F852C), R.string.color_olive),
    "brown" to ColorLook(Color(0xFFA6705A), R.string.color_brown),
)

private val symbols = linkedMapOf(
    "basket" to SymbolLook(Icons.Outlined.ShoppingBasket, R.string.symbol_basket),
    "cutlery" to SymbolLook(Icons.Outlined.Restaurant, R.string.symbol_cutlery),
    "home" to SymbolLook(Icons.Outlined.Home, R.string.symbol_home),
    "bus" to SymbolLook(Icons.Outlined.DirectionsBus, R.string.symbol_bus),
    "bag" to SymbolLook(Icons.Outlined.ShoppingBag, R.string.symbol_bag),
    "ticket" to SymbolLook(Icons.Outlined.ConfirmationNumber, R.string.symbol_ticket),
    "heart" to SymbolLook(Icons.Outlined.Favorite, R.string.symbol_heart),
    "umbrella" to SymbolLook(Icons.Outlined.Umbrella, R.string.symbol_umbrella),
    "cycle" to SymbolLook(Icons.Outlined.Autorenew, R.string.symbol_cycle),
    "dots" to SymbolLook(Icons.Outlined.MoreHoriz, R.string.symbol_dots),
    "banknote" to SymbolLook(Icons.Outlined.Payments, R.string.symbol_banknote),
    "gift" to SymbolLook(Icons.Outlined.CardGiftcard, R.string.symbol_gift),
    "car" to SymbolLook(Icons.Outlined.DirectionsCar, R.string.symbol_car),
    "fuel" to SymbolLook(Icons.Outlined.LocalGasStation, R.string.symbol_fuel),
    "phone" to SymbolLook(Icons.Outlined.Smartphone, R.string.symbol_phone),
    "book" to SymbolLook(Icons.AutoMirrored.Outlined.MenuBook, R.string.symbol_book),
    "child" to SymbolLook(Icons.Outlined.ChildCare, R.string.symbol_child),
    "pet" to SymbolLook(Icons.Outlined.Pets, R.string.symbol_pet),
    "plane" to SymbolLook(Icons.Outlined.Flight, R.string.symbol_plane),
    "sport" to SymbolLook(Icons.Outlined.FitnessCenter, R.string.symbol_sport),
    "music" to SymbolLook(Icons.Outlined.MusicNote, R.string.symbol_music),
    "tools" to SymbolLook(Icons.Outlined.Build, R.string.symbol_tools),
    "coffee" to SymbolLook(Icons.Outlined.LocalCafe, R.string.symbol_coffee),
    "bank" to SymbolLook(Icons.Outlined.AccountBalance, R.string.symbol_bank),
)

/** Names of the starter categories, in the language of the phone. */
private val starterNames = mapOf(
    "groceries" to R.string.category_groceries,
    "eating_out" to R.string.category_eating_out,
    "housing" to R.string.category_housing,
    "transport" to R.string.category_transport,
    "shopping" to R.string.category_shopping,
    "leisure" to R.string.category_leisure,
    "health" to R.string.category_health,
    "insurance" to R.string.category_insurance,
    "subscriptions" to R.string.category_subscriptions,
    "expense_other" to R.string.category_expense_other,
    "salary" to R.string.category_salary,
    "gift" to R.string.category_gift,
    "income_other" to R.string.category_income_other,
)

val categoryColors: List<String> = colors.keys.toList()
val categorySymbols: List<String> = symbols.keys.toList()

fun categoryColor(color: String): Color = (colors[color] ?: colors.getValue("grey")).color

fun categoryIcon(symbol: String): ImageVector = (symbols[symbol] ?: symbols.getValue("dots")).icon

/** Spoken name of a palette colour. */
@Composable
fun colorName(color: String): String = stringResource((colors[color] ?: colors.getValue("grey")).label)

/** Spoken name of a symbol. */
@Composable
fun symbolName(symbol: String): String = stringResource((symbols[symbol] ?: symbols.getValue("dots")).label)

/** The user's own name, or the translated one of a starter category. */
@Composable
fun categoryName(category: Category): String =
    category.name ?: starterNames[category.key]?.let { stringResource(it) } ?: category.key.orEmpty()

/** The symbol of a category in white on its colour. Decorative: the name always stands next to it. */
@Composable
fun CategoryBadge(color: String, symbol: String, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).background(categoryColor(color), CircleShape), contentAlignment = Alignment.Center) {
        Icon(categoryIcon(symbol), contentDescription = null, tint = Color.White, modifier = Modifier.size(size * 0.6f))
    }
}
