# The invitation to the Discord (Kasax Lounge). A click anywhere on it opens the invite; it never expires. It comes every
# 45 minutes like the server ad, half way between two of them (load.mcfunction starts it 22.5 minutes after the ad).
tellraw @a {text:"",click_event:{action:"open_url",url:"https://discord.com/invite/zuZVtVvJaY"},hover_event:{action:"show_text",value:[{text:"Kasax Lounge",color:"aqua"},{text:" on Discord\nNews, help and other Dreamcraft players",color:"gray"}]},extra:[{text:"[Dreamcraft] ",color:"light_purple"},{text:"Join our Discord for news, help and other players! ",color:"white"},{text:"[Join the Discord]",color:"aqua",underlined:true}]}
schedule function dreamcraft_ads:discord 54000t replace
# Counts the invitations: scoreboard players get #discord dreamcraft_ads
scoreboard players add #discord dreamcraft_ads 1
