# Plataforma de Venda de Ingressos — Visão do Projeto

> Este documento explica **o que** o sistema faz, em palavras simples.
> O **como** ele será construído está no arquivo `02-arquitetura.md`.

## 1. O que é o sistema

É um sistema para vender ingressos de eventos com lugar marcado, como shows, peças de teatro e jogos.

Quem organiza o evento cadastra a data, o local, os lugares e os preços. Quem quer ir ao evento escolhe o lugar, paga e recebe o ingresso. No dia, o ingresso é conferido na entrada.

## 2. Qual problema ele resolve

Quando um evento é muito procurado, milhares de pessoas tentam comprar ao mesmo tempo. Nessa hora, três coisas não podem acontecer:

1. **Duas pessoas comprarem o mesmo lugar.**
2. **Alguém pagar e ficar sem ingresso.**
3. **Alguém ser cobrado duas vezes pela mesma compra.**

O objetivo do sistema é garantir que nada disso aconteça, mesmo com muita gente comprando junto e mesmo quando alguma parte do sistema falha no meio do caminho.

## 3. Quem usa o sistema

| Pessoa | O que faz |
|---|---|
| **Comprador** | Procura eventos, escolhe lugares, paga, recebe e cancela ingressos. |
| **Organizador** | Cria e gerencia seus eventos, define lugares e preços, acompanha as vendas. |
| **Porteiro** | Confere os ingressos na entrada do evento. |
| **Administrador** | Cuida da plataforma inteira e resolve problemas. |

## 4. Como funciona uma compra

1. O comprador abre a página do evento e vê quais lugares estão livres.
2. Ele escolhe os lugares que quer.
3. O sistema **segura** esses lugares para ele por **10 minutos**. Durante esse tempo, ninguém mais consegue pegar esses lugares.
4. Ele faz o pagamento.
5. Se o pagamento for aprovado, os lugares passam a ser dele e os ingressos são enviados por e-mail.
6. Se o pagamento for recusado ou os 10 minutos acabarem, os lugares voltam a ficar livres para outras pessoas.

## 5. Regras do negócio

### 5.1 Eventos

- Todo evento tem nome, descrição, local, data e horário.
- Um evento passa por estas fases, nesta ordem:
  - **Rascunho:** o organizador ainda está montando. Ninguém mais vê.
  - **Publicado:** todos veem, mas ainda não dá para comprar.
  - **Vendas abertas:** já dá para comprar.
  - **Vendas encerradas:** não dá mais para comprar.
  - **Realizado:** o evento já aconteceu.
- Um evento também pode ser **cancelado** a qualquer momento antes de acontecer.
- O organizador define quando as vendas abrem e quando fecham.
- As vendas fecham sozinhas 2 horas antes do início do evento, se o organizador não tiver fechado antes.
- Depois que as vendas abrem, o organizador não pode mais mudar a data, o local nem os lugares. Ele só pode corrigir textos (nome e descrição).
- Um organizador só mexe nos próprios eventos.

### 5.2 Lugares e preços

- O local é dividido em **setores** (por exemplo: pista, cadeira inferior, camarote).
- Cada setor tem seus lugares, identificados por fila e número.
- Cada setor tem um preço. Todos os lugares do mesmo setor custam o mesmo.
- O preço não pode ser zero nem negativo.
- Mudar o preço não afeta quem já comprou nem quem já está com o lugar seguro.
- Cada lugar está sempre em uma destas situações: **livre**, **seguro para alguém** ou **vendido**.

### 5.3 Escolha e reserva de lugares

- Para escolher lugares, a pessoa precisa estar com a conta aberta (logada).
- Cada pessoa pode ter no máximo **6 ingressos por evento**, somando todas as suas compras.
- Ao escolher, os lugares ficam seguros por **10 minutos**.
- Ou a pessoa consegue **todos** os lugares que escolheu, ou **nenhum**. Nunca fica com só uma parte.
- Se duas pessoas escolherem o mesmo lugar no mesmo instante, só uma consegue. A outra recebe um aviso para escolher outro.
- Cada pessoa só pode ter **uma reserva em andamento por evento**. Para escolher outros lugares, ela precisa desistir da reserva atual.
- A pessoa pode desistir da reserva antes de pagar. Os lugares voltam a ficar livres na hora.
- Quando os 10 minutos acabam sem pagamento, os lugares são liberados sozinhos.

### 5.4 Pagamento

- O pagamento só pode ser feito enquanto a reserva estiver valendo.
- O valor cobrado é a soma dos preços dos lugares no momento em que foram reservados.
- **Pagamento aprovado:** a compra é confirmada e os ingressos são gerados.
- **Pagamento recusado:** a pessoa pode tentar de novo, desde que os 10 minutos não tenham acabado.
- **Pagamento demorando para responder:** os lugares continuam seguros até a resposta chegar.
- Se a aprovação chegar **depois** que a reserva venceu, o dinheiro é devolvido por completo e a pessoa é avisada.
- Clicar duas vezes no botão de pagar **não** gera duas cobranças.
- Neste projeto o pagamento é **simulado**: nenhum dinheiro de verdade é movimentado.

### 5.5 Ingressos

- Cada lugar comprado gera **um ingresso**.
- Cada ingresso tem um código único, que não se repete.
- O ingresso mostra: evento, data, local, setor, fila, número do lugar e nome do comprador.
- Os ingressos são enviados por e-mail e também ficam disponíveis na conta do comprador.
- O comprador pode consultar todas as suas compras e ingressos a qualquer momento.

### 5.6 Cancelamento e devolução do dinheiro

- O comprador pode cancelar a compra se as duas condições forem verdadeiras:
  - faz até **7 dias** que ele comprou; **e**
  - faltam mais de **48 horas** para o evento.
- Ao cancelar, **todos** os ingressos daquela compra são cancelados juntos.
- Ingresso cancelado não vale mais e o lugar volta a ficar livre para venda.
- O dinheiro é devolvido por completo.
- Se o **evento for cancelado**, todas as compras são canceladas e todo o dinheiro é devolvido automaticamente, sem o comprador precisar pedir.
- Um ingresso que já foi usado na entrada não pode ser cancelado.

### 5.7 Entrada no evento

- Na entrada, o porteiro confere o código do ingresso.
- Cada ingresso só pode ser usado **uma vez**.
- Se o mesmo código aparecer de novo, a entrada é recusada e o sistema mostra a hora em que ele já foi usado.
- Ingresso cancelado ou de outro evento é recusado.
- A conferência só funciona a partir de 3 horas antes do início do evento.

### 5.8 Fila de espera em dias de muita procura

- Quando muita gente entra ao mesmo tempo, as pessoas entram em uma **fila de espera**.
- A fila respeita a ordem de chegada.
- A pessoa vê sua posição na fila.
- Quando chega a vez, ela tem **5 minutos** para começar a escolher os lugares. Se não começar, perde a vez.

### 5.9 Avisos ao comprador

O comprador recebe um e-mail quando:

- a compra é confirmada (com os ingressos);
- o pagamento é recusado;
- a reserva vence sem pagamento;
- a compra é cancelada e o dinheiro devolvido;
- o evento é cancelado.

### 5.10 Acompanhamento pelo organizador

O organizador consegue ver, para cada evento seu:

- quantos lugares foram vendidos, quantos estão seguros e quantos estão livres;
- quanto foi arrecadado;
- quantas pessoas já entraram no dia do evento.

### 5.11 Contas de usuário

- Para comprar, a pessoa cria uma conta com nome, e-mail e senha.
- Não podem existir duas contas com o mesmo e-mail.
- Toda conta nova começa como comprador. Só o administrador pode transformar uma conta em organizador, porteiro ou administrador.
- O administrador pode desativar uma conta. Uma conta desativada não consegue entrar no sistema, mas seus dados e suas compras continuam guardados.
- Uma conta desativada pode ser reativada pelo administrador.

## 6. O que o sistema precisa garantir sempre

Estas são as promessas mais importantes. Se uma delas quebrar, o sistema falhou.

1. Um lugar nunca é vendido para duas pessoas.
2. Ninguém é cobrado duas vezes pela mesma compra.
3. Quem pagou recebe o ingresso ou recebe o dinheiro de volta. Nunca fica sem os dois.
4. Lugar que não foi pago sempre volta a ficar livre.
5. Um ingresso só dá entrada uma vez.
6. Se uma parte do sistema cair, nada se perde: quando ela voltar, o que estava pendente é concluído.

## 7. O que fica de fora (por enquanto)

- Cobrança com dinheiro de verdade.
- Telas bonitas para o usuário (o foco é a parte de trás do sistema).
- Meia-entrada e cupons de desconto.
- Transferir ingresso para outra pessoa.
- Eventos sem lugar marcado.
- Aplicativo de celular.

Esses itens podem virar melhorias no futuro.

## 8. Como saber se o projeto deu certo

- Em um teste com milhares de pessoas tentando comprar os mesmos lugares ao mesmo tempo, **nenhum lugar é vendido duas vezes**.
- Em um teste em que partes do sistema são desligadas no meio das compras, **nenhuma compra se perde** e ninguém fica sem ingresso ou sem dinheiro.
- Qualquer pessoa consegue baixar o projeto e colocá-lo para funcionar com um único comando.
- Quem lê a documentação entende o que o sistema faz e por que cada decisão foi tomada.

## 9. Pequeno dicionário

| Palavra | Significado |
|---|---|
| **Evento** | O show, peça ou jogo que está sendo vendido. |
| **Setor** | Uma área do local, com preço próprio. |
| **Lugar** | Um assento específico (fila e número). |
| **Reserva** | Quando o sistema segura lugares para alguém por 10 minutos. |
| **Compra** | Uma reserva que foi paga. |
| **Ingresso** | O comprovante que dá direito a entrar, um por lugar. |
| **Devolução** | Quando o dinheiro volta para o comprador. |
| **Conferência** | A checagem do ingresso na entrada do evento. |
