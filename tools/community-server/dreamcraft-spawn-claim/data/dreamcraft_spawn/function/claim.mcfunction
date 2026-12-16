# The world spawn of the community server is 464 110 256. 48 blocks to each side = chunks 26..31 x 13..18 (36 chunks)
# become a server claim. /oclaims needs a player to run it, any online player will do: the claim belongs to the server.
# "anyway": the player may be far from the spawn. Runs once; for a new claim set #claimed to 0.
execute as @a[limit=1] run oclaims server claim 416 208 511 303 anyway
scoreboard players set #claimed dreamcraft_spawn 1
