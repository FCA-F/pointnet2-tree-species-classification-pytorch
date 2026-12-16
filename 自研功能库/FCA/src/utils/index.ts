export function makeMap(str: string, expectsLowerCase = false): (value: string) => boolean {
  const values = new Set(str.split(','))
  return expectsLowerCase
    ? (value: string) => values.has(value.toLowerCase())
    : (value: string) => values.has(value)
}
