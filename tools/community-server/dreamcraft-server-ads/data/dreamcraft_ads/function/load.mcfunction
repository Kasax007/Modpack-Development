# Starts the 45 minute timer (54000 ticks) at every server start and /reload; "replace" keeps a single timer.
# The timer counts game ticks, so it waits while the server is paused (pause-when-empty-seconds).
# Counter of the messages sent, see announce.mcfunction (the line fails harmlessly when it exists).
scoreboard objectives add dreamcraft_ads dummy
schedule function dreamcraft_ads:announce 54000t replace
