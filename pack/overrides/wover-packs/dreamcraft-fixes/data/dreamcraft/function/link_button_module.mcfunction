# RFTools Utility on Fabric: a right-click with a Button Module on a Redstone Receiver or Transmitter says "Channel set to N!",
# but writes N where the button never reads it (README.txt). This copies N to the button and keeps its label and colours.
advancement revoke @s only dreamcraft:link_button_module
data remove storage dreamcraft:rftools link
data modify storage dreamcraft:rftools link.hand set from entity @s SelectedItem
execute unless data storage dreamcraft:rftools link.hand{id:"rftoolsutility:button_module"} run return 0
execute unless data storage dreamcraft:rftools link.hand.components."rftoolsutility:redstonechannel_data".channel run return 0
data modify storage dreamcraft:rftools link.button set value {line:"",channel:-1,toggle:0b,button:"",color:16777215,buttonColor:16777215,align:"Left"}
data modify storage dreamcraft:rftools link.button merge from storage dreamcraft:rftools link.hand.components."rftoolsutility:module_button_data"
data modify storage dreamcraft:rftools link.button.channel set from storage dreamcraft:rftools link.hand.components."rftoolsutility:redstonechannel_data".channel
function dreamcraft:link_button_module_set with storage dreamcraft:rftools link
