import { Pipe, PipeTransform } from '@angular/core';
import { CATEGORY_ICONS, CATEGORY_LABELS, Category } from '../../core/models';

/** `'GROCERIES' | categoryLabel` → `Supermercado`; `| categoryLabel:'icon'` → Material icon name. */
@Pipe({ name: 'categoryLabel' })
export class CategoryLabelPipe implements PipeTransform {
  transform(category: Category | string | null | undefined, what: 'label' | 'icon' = 'label'): string {
    if (!category) return '';
    const table: Record<string, string> = what === 'icon' ? CATEGORY_ICONS : CATEGORY_LABELS;
    return table[category] ?? (what === 'icon' ? 'category' : category);
  }
}
