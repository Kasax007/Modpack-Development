# The chat message. A click anywhere on it opens BisectHosting's order page with Dreamcraft 26.3 preinstalled
# (6 GB plan as BisectHosting recommends for 1-4 players, partner id 4395, pack 27187); the code gives 25% off the
# first month. Then the next message in 45 minutes.
tellraw @a {text:"",click_event:{action:"open_url",url:"https://www.bisecthosting.com/modredirect.php?pid=597&configoption%5B2553%5D=25893&configoption%5B29%5D=27187&source=mod&aid=4395"},hover_event:{action:"show_text",value:[{text:"BisectHosting",color:"aqua"},{text:" with Dreamcraft 26.3 preinstalled\nCode ",color:"gray"},{text:"KASAX007",color:"gold"},{text:": 25% off your first month",color:"gray"}]},extra:[{text:"[Dreamcraft] ",color:"light_purple"},{text:"Want your own server? Use my code ",color:"white"},{text:"KASAX007",color:"gold",bold:true},{text:" for 25% off your first month! ",color:"white"},{text:"[Get your server]",color:"aqua",underlined:true}]}
schedule function dreamcraft_ads:announce 54000t replace
# Counts the messages, so the console can check that they come: scoreboard players get #sent dreamcraft_ads
scoreboard players add #sent dreamcraft_ads 1
