# Month start and account are part of the model from version 1.0

Version 1.0 always starts the budget month on the 1st and has a single account, but both are stored from the beginning: every budget computation takes the month start as a parameter, and every entry references an account. Choosing the month start (1.1) and several accounts with transfers (1.2) then need no migration of existing data and no rewrite of every monthly sum.
