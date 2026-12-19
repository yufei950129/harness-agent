export type TreeNode<T> = T & { children?: TreeNode<T>[] }

/** 把 parentId 扁平列表组装成 Element Plus 可直接使用的树。 */
export function buildTree<T extends { id: number; parentId: number }>(
  items: T[],
): TreeNode<T>[] {
  const nodes = new Map<number, TreeNode<T>>()
  for (const item of items) nodes.set(item.id, { ...item })
  const roots: TreeNode<T>[] = []
  for (const node of nodes.values()) {
    const parent = node.parentId ? nodes.get(node.parentId) : undefined
    if (parent) {
      ;(parent.children ??= []).push(node)
    } else {
      roots.push(node)
    }
  }
  const sort = (list: TreeNode<T>[]) => {
    list.sort(
      (left, right) =>
        Number((left as { orderNum?: number }).orderNum ?? 0) -
        Number((right as { orderNum?: number }).orderNum ?? 0),
    )
    for (const node of list) if (node.children?.length) sort(node.children)
  }
  sort(roots)
  return roots
}

export function flattenTree<T extends { children?: T[] }>(items: T[]): T[] {
  return items.flatMap((item) => [item, ...(item.children?.length ? flattenTree(item.children) : [])])
}
