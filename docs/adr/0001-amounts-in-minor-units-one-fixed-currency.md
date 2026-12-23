# Amounts in minor units, one currency fixed by the first entry

Every amount is stored as a whole number in the smallest unit of the currency (cents, or whole yen), never as a floating-point number, so sums and budgets are exact. An installation has exactly one currency: preset from the phone's region on first start and changeable only while no amount is stored, neither in an entry, a budget, a recurring entry nor a due entry. Changing it later would reinterpret every stored number, because currencies differ in decimal places (1050 cents are 10.50 €, but 1050 yen are 1,050 ¥).

## Considered Options

- Free change between currencies with the same number of decimal places (€ to CHF): rejected by the owner as needlessly subtle.
- Rewriting all amounts on a change of decimal places: rejected, it rounds and is easy to get wrong.
- Several currencies with conversion: rejected, it needs exchange rates and therefore the internet.
