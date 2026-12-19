<template>
  <li class="mind-node" :class="[`is-${node.role}`, { 'is-root': root, 'is-problem': node.problem }]">
    <article class="mind-card">
      <header class="mind-card-head">
        <span class="mind-avatar">{{ node.name.slice(0, 1) }}</span>
        <div class="mind-title">
          <strong :title="node.name">{{ node.name }}</strong>
          <span class="mind-role">{{ node.roleLabel }}</span>
        </div>
        <span v-if="node.problem" class="mind-problem">{{ node.problem }}</span>
      </header>
      <p v-if="node.description" class="mind-desc">{{ node.description }}</p>
      <div v-if="!node.problem" class="mind-capabilities">
        <div class="mind-capability">
          <span>技能</span>
          <div>
            <em v-for="skill in node.skills" :key="skill">#{{ skill }}</em>
            <b v-if="!node.skills.length">默认能力</b>
          </div>
        </div>
        <div class="mind-capability">
          <span>工具</span>
          <div>
            <em v-for="tool in node.tools" :key="tool" class="is-tool">@{{ tool }}</em>
            <b v-if="!node.tools.length">默认工具</b>
          </div>
        </div>
      </div>
    </article>

    <ul v-if="node.children.length" class="mind-children">
      <AgentMindMapNode
        v-for="child in node.children"
        :key="child.key"
        :node="child"
      />
    </ul>
  </li>
</template>

<script setup lang="ts">
import type { AgentMindMapNode } from '@/types/agentStructure'

defineOptions({ name: 'AgentMindMapNode' })

withDefaults(
  defineProps<{
    node: AgentMindMapNode
    root?: boolean
  }>(),
  {
    root: false,
  },
)
</script>

<style scoped>
.mind-node {
  position: relative;
  display: flex;
  flex-direction: column;
  align-items: center;
  list-style: none;
}

.mind-node:not(.is-root) {
  padding-top: 28px;
}

.mind-node:not(.is-root)::before {
  position: absolute;
  top: 0;
  left: 50%;
  width: 1px;
  height: 28px;
  background: #d4ddd9;
  content: '';
}

.mind-card {
  width: 244px;
  padding: 11px 12px 10px;
  border: 1px solid var(--line);
  border-radius: 11px;
  background: #fff;
  box-shadow: 0 2px 8px rgba(28, 43, 37, 0.05);
  transition:
    border-color 150ms ease,
    box-shadow 150ms ease,
    transform 150ms ease;
}

.mind-card:hover {
  border-color: #c7dcd6;
  box-shadow: 0 7px 20px rgba(28, 43, 37, 0.09);
  transform: translateY(-1px);
}

.is-root > .mind-card {
  width: 310px;
  border-color: #9ed5cb;
  background: linear-gradient(135deg, #effcf8 0%, #fff 78%);
  box-shadow: 0 8px 24px rgba(15, 118, 110, 0.1);
}

.is-inline > .mind-card {
  border-style: dashed;
  background: #fbfcfb;
}

.is-problem > .mind-card {
  border-color: #f0caca;
  background: #fff8f7;
}

.mind-card-head {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.mind-avatar {
  display: inline-grid;
  width: 28px;
  height: 28px;
  flex: none;
  place-items: center;
  border-radius: 9px;
  background: var(--brand);
  color: #fff;
  font-size: 12px;
  font-weight: 700;
}

.is-inline .mind-avatar {
  background: #6d7975;
}

.mind-title {
  display: flex;
  min-width: 0;
  flex: 1;
  flex-direction: column;
  gap: 2px;
}

.mind-title strong {
  overflow: hidden;
  color: var(--text-1);
  font-size: 12.5px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.mind-role {
  width: fit-content;
  padding: 1px 6px;
  border-radius: 999px;
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 9px;
  font-weight: 600;
}

.mind-problem {
  flex: none;
  padding: 2px 7px;
  border-radius: 999px;
  background: #fff0f0;
  color: #c43737;
  font-size: 9px;
}

.mind-desc {
  display: -webkit-box;
  overflow: hidden;
  margin: 7px 0 0;
  color: var(--text-2);
  font-size: 10px;
  line-height: 1.45;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.mind-capabilities {
  display: flex;
  flex-direction: column;
  gap: 5px;
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px solid var(--line-soft);
}

.mind-capability {
  display: grid;
  grid-template-columns: 28px minmax(0, 1fr);
  gap: 6px;
  align-items: start;
}

.mind-capability > span {
  color: var(--text-3);
  font-size: 9px;
  line-height: 18px;
}

.mind-capability > div {
  display: flex;
  min-width: 0;
  flex-wrap: wrap;
  gap: 4px;
}

.mind-capability em {
  max-width: 100%;
  overflow: hidden;
  padding: 1px 6px;
  border-radius: 5px;
  background: var(--brand-tint);
  color: var(--brand);
  font-size: 9px;
  font-style: normal;
  line-height: 16px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.mind-capability em.is-tool {
  background: #f3f6f5;
  color: #41665b;
}

.mind-capability b {
  color: var(--text-3);
  font-size: 9.5px;
  font-weight: 400;
  line-height: 18px;
}

.mind-children {
  position: relative;
  display: flex;
  justify-content: center;
  align-items: flex-start;
  gap: 20px;
  margin: 0;
  padding: 28px 0 0;
  list-style: none;
}

.mind-children::before {
  position: absolute;
  top: 0;
  left: 50%;
  width: 1px;
  height: 28px;
  background: #d4ddd9;
  content: '';
}

.mind-children > :deep(.mind-node)::after {
  position: absolute;
  top: -28px;
  left: 0;
  width: 100%;
  border-top: 1px solid #d4ddd9;
  content: '';
}

.mind-children > :deep(.mind-node):first-child::after {
  left: 50%;
  width: 50%;
}

.mind-children > :deep(.mind-node):last-child::after {
  left: 0;
  width: 50%;
}

.mind-children > :deep(.mind-node):only-child::after {
  display: none;
}
</style>
