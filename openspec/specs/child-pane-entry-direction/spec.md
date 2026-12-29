# child-pane-entry-direction Specification

## Purpose
子栏已经有内容时，再从父栏点开另一项，换页的上下方向由两个入口的位置决定，动画与切换栏目时父栏的上下移动一致。

## Requirements

### Requirement: Child pane follows entry order

子栏已有一页时，从父栏点开另一个入口，新页 MUST 按新入口相对上一个入口的上下进入。新入口在下面，新页 MUST 自下而上进入；新入口在上面，新页 MUST 自上而下进入。两个入口一样高时，新页 MUST 从下方进入。位移 MUST 与切换栏目时父栏的上下移动相同（56dp，带回弹）。旧页与新页 MUST 同时移动。MUST NOT 等旧页先消失再让新页进入，也 MUST NOT 再使用与入口位置无关的固定淡入。

#### Scenario: New entry is below the previous one

- **WHEN** 子栏已打开上面的一项，用户再点父栏里更下面的一项
- **THEN** 子栏新页 MUST 从下方进入
- **AND** 移动幅度 MUST 与切换栏目时父栏的上下移动相同

#### Scenario: Entries are at the same height

- **WHEN** 子栏已打开一项，用户再点父栏里与它一样高的另一项
- **THEN** 子栏新页 MUST 从下方进入

#### Scenario: Old and new pages move together

- **WHEN** 子栏已打开一项，用户再点父栏里的另一项
- **THEN** 旧页与新页 MUST 同时按上下方向移动
- **AND** MUST NOT 先完成旧页退场再开始新页进场

#### Scenario: New entry is above the previous one

- **WHEN** 子栏已打开下面的一项，用户再点父栏里更上面的一项
- **THEN** 子栏新页 MUST 从上方进入
