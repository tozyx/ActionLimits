// Run with Node or Rhino. The harness only models the two KubeJS event callbacks.
function collectElytraData(source) {
  const callbacks = {}
  const ServerEvents = {
    recipes(callback) { callbacks.recipes = callback },
    generateData(stage, callback) {
      if (stage !== 'after_mods') throw new Error('Unexpected data stage')
      callbacks.data = callback
    }
  }
  Function('ServerEvents', source)(ServerEvents)
  const result = {}
  // Data generation runs independently of recipe registration.
  callbacks.data({
    json(path, rule) {
      result.path = path
      result.rule = rule
    }
  })
  callbacks.recipes({
    shaped(output, pattern, key) {
      result.output = output
      result.pattern = pattern
      result.key = key
      return { id(value) { result.recipe = value } }
    }
  })
  if (result.path !== 'example:crafting_limits/elytra_once.json' ||
      result.recipe !== 'example:craft_elytra' ||
      result.output !== 'minecraft:elytra' ||
      result.rule.recipes.length !== 1 || result.rule.recipes[0] !== result.recipe ||
      result.rule.count_unit !== 'crafts' || result.rule.automation !== 'deny') {
    throw new Error('Unexpected recipe or rule: ' + JSON.stringify(result))
  }
  return result
}
