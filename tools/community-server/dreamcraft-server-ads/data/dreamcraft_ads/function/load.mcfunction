# Starts the 45 minute timer (54000 ticks) at every server start and /reload; "replace" keeps a single timer.
# The timer counts game ticks, so it waits while the server is paused (pause-when-empty-seconds).
schedule function dreamcraft_ads:announce 54000t replace
