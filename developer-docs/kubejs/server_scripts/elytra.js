// Keep this ID shared by the recipe and the generated rule.
const actionLimitsElytraRecipe = 'example:craft_elytra'

ServerEvents.recipes(event => {
  event.shaped('minecraft:elytra', [
    'P P',
    'PNP',
    'P P'
  ], {
    P: 'minecraft:phantom_membrane',
    N: 'minecraft:nether_star'
  }).id(actionLimitsElytraRecipe)
})

// The path after crafting_limits/ is the persistent rule ID within this namespace.
ServerEvents.generateData('after_mods', event => {
  event.json('example:crafting_limits/elytra_once.json', {
    recipes: [actionLimitsElytraRecipe],
    limit: 1,
    count_unit: 'crafts',
    automation: 'deny'
  })
})
